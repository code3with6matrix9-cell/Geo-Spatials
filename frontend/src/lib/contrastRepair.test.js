import { describe, expect, it } from "vitest";
import { getContrastRatio, repairContrastPair } from "./contrastRepair.js";

function relativeLuminance(color) {
  const hex = color.slice(1);
  const digits =
    hex.length === 3
      ? [...hex].map((digit) => `${digit}${digit}`).join("")
      : hex;
  const [red, green, blue] = [0, 2, 4].map((offset) => {
    const channel = Number.parseInt(digits.slice(offset, offset + 2), 16) / 255;
    return channel <= 0.04045
      ? channel / 12.92
      : ((channel + 0.055) / 1.055) ** 2.4;
  });

  return 0.2126 * red + 0.7152 * green + 0.0722 * blue;
}

function hue(color) {
  const hex = color.slice(1);
  const digits =
    hex.length === 3
      ? [...hex].map((digit) => `${digit}${digit}`).join("")
      : hex;
  const [red, green, blue] = [0, 2, 4].map(
    (offset) => Number.parseInt(digits.slice(offset, offset + 2), 16) / 255,
  );
  const max = Math.max(red, green, blue);
  const min = Math.min(red, green, blue);
  const delta = max - min;

  if (delta === 0) return null;
  if (max === red) return (60 * (((green - blue) / delta) % 6) + 360) % 360;
  if (max === green) return 60 * ((blue - red) / delta + 2);
  return 60 * ((red - green) / delta + 4);
}

describe("contrastRepair", () => {
  it("calculates known WCAG contrast ratios", () => {
    expect(getContrastRatio("#000", "#fff")).toBeCloseTo(21);
    expect(getContrastRatio("#777777", "#ffffff")).toBeCloseTo(4.478, 2);
  });

  it("leaves a passing pair unchanged", () => {
    expect(repairContrastPair("#000000", "#ffffff")).toEqual({
      foreground: "#000000",
      background: "#ffffff",
      ratio: 21,
      repaired: false,
      adjusted: "none",
    });
  });

  it("deepens the surface for light text without flipping luminance order", () => {
    const result = repairContrastPair("#ffffff", "#f6bf56");

    expect(result.repaired).toBe(true);
    expect(result.adjusted).toBe("background");
    expect(result.ratio).toBeGreaterThanOrEqual(4.5);
    expect(relativeLuminance(result.foreground)).toBeGreaterThan(
      relativeLuminance(result.background),
    );
    expect(result.foreground).toBe("#ffffff");
    const hueDifference = Math.abs(hue("#f6bf56") - hue(result.background));
    expect(Math.min(hueDifference, 360 - hueDifference)).toBeLessThan(1.5);
  });

  it("adjusts near-threshold text when a smaller foreground change suffices", () => {
    const result = repairContrastPair("#777777", "#ffffff");

    expect(result.repaired).toBe(true);
    expect(result.adjusted).toBe("foreground");
    expect(result.ratio).toBeGreaterThanOrEqual(4.5);
    expect(result.background).toBe("#ffffff");
  });

  it("rejects malformed colors, invalid thresholds, and impossible repairs", () => {
    expect(() => getContrastRatio("rebeccapurple", "#ffffff")).toThrow(
      TypeError,
    );
    expect(() => repairContrastPair("#000", "#fff", 1)).toThrow(RangeError);
    expect(() => repairContrastPair("#777", "#777", 21)).toThrow(RangeError);
  });
});
