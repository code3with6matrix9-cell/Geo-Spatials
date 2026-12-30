const LIGHTNESS_STEPS = 1000;

function parseHexColor(color) {
  if (typeof color !== "string" || !/^#(?:[\da-f]{3}|[\da-f]{6})$/i.test(color)) {
    throw new TypeError(`Expected a 3- or 6-digit hex color; received ${color}`);
  }

  const hex = color.slice(1);
  const digits =
    hex.length === 3
      ? [...hex].map((digit) => `${digit}${digit}`).join("")
      : hex;

  return {
    r: Number.parseInt(digits.slice(0, 2), 16) / 255,
    g: Number.parseInt(digits.slice(2, 4), 16) / 255,
    b: Number.parseInt(digits.slice(4, 6), 16) / 255,
  };
}

function toHsl({ r, g, b }) {
  const max = Math.max(r, g, b);
  const min = Math.min(r, g, b);
  const delta = max - min;
  const lightness = (max + min) / 2;
  let hue = 0;
  let saturation = 0;

  if (delta !== 0) {
    saturation = delta / (1 - Math.abs(2 * lightness - 1));

    if (max === r) {
      hue = 60 * (((g - b) / delta) % 6);
    } else if (max === g) {
      hue = 60 * ((b - r) / delta + 2);
    } else {
      hue = 60 * ((r - g) / delta + 4);
    }

    if (hue < 0) hue += 360;
  }

  return { hue, saturation, lightness };
}

function fromHsl({ hue, saturation, lightness }) {
  const chroma = (1 - Math.abs(2 * lightness - 1)) * saturation;
  const huePart = hue / 60;
  const second = chroma * (1 - Math.abs((huePart % 2) - 1));
  const match = lightness - chroma / 2;
  let channels;

  if (huePart < 1) channels = [chroma, second, 0];
  else if (huePart < 2) channels = [second, chroma, 0];
  else if (huePart < 3) channels = [0, chroma, second];
  else if (huePart < 4) channels = [0, second, chroma];
  else if (huePart < 5) channels = [second, 0, chroma];
  else channels = [chroma, 0, second];

  return `#${channels
    .map((channel) =>
      Math.round((channel + match) * 255)
        .toString(16)
        .padStart(2, "0"),
    )
    .join("")}`;
}

function linearize(channel) {
  return channel <= 0.04045
    ? channel / 12.92
    : ((channel + 0.055) / 1.055) ** 2.4;
}

function luminance(color) {
  const { r, g, b } = parseHexColor(color);
  return (
    0.2126 * linearize(r) +
    0.7152 * linearize(g) +
    0.0722 * linearize(b)
  );
}

/**
 * Calculate the WCAG relative-luminance contrast ratio for two hex colors.
 */
export function getContrastRatio(foreground, background) {
  const foregroundLuminance = luminance(foreground);
  const backgroundLuminance = luminance(background);
  const lighter = Math.max(foregroundLuminance, backgroundLuminance);
  const darker = Math.min(foregroundLuminance, backgroundLuminance);

  return (lighter + 0.05) / (darker + 0.05);
}

/**
 * Repair one text/surface pair using the smallest HSL-lightness adjustment.
 * The search prefers the background on ties and never reverses luminance order.
 */
export function repairContrastPair(
  foreground,
  background,
  minimumRatio = 4.5,
) {
  if (
    typeof minimumRatio !== "number" ||
    !Number.isFinite(minimumRatio) ||
    minimumRatio <= 1 ||
    minimumRatio > 21
  ) {
    throw new RangeError("minimumRatio must be greater than 1 and at most 21");
  }

  const initialRatio = getContrastRatio(foreground, background);
  if (initialRatio >= minimumRatio) {
    return {
      foreground,
      background,
      ratio: initialRatio,
      repaired: false,
      adjusted: "none",
    };
  }

  const originalForeground = toHsl(parseHexColor(foreground));
  const originalBackground = toHsl(parseHexColor(background));
  const polarity =
    luminance(foreground) >= luminance(background) ? 1 : -1;

  for (let step = 1; step <= LIGHTNESS_STEPS; step += 1) {
    const delta = step / LIGHTNESS_STEPS;

    for (const adjusted of ["background", "foreground"]) {
      const original =
        adjusted === "background" ? originalBackground : originalForeground;

      for (const direction of [-1, 1]) {
        const lightness = original.lightness + direction * delta;
        if (lightness < 0 || lightness > 1) continue;

        const candidate = fromHsl({ ...original, lightness });
        const candidateForeground =
          adjusted === "foreground" ? candidate : foreground;
        const candidateBackground =
          adjusted === "background" ? candidate : background;
        const candidatePolarity =
          luminance(candidateForeground) - luminance(candidateBackground);

        if (polarity * candidatePolarity <= 0) continue;

        const ratio = getContrastRatio(
          candidateForeground,
          candidateBackground,
        );
        if (ratio < minimumRatio) continue;

        return {
          foreground: candidateForeground,
          background: candidateBackground,
          ratio,
          repaired: true,
          adjusted,
        };
      }
    }
  }

  throw new RangeError(
    `Could not reach a contrast ratio of ${minimumRatio} without reversing text/surface luminance order`,
  );
}
