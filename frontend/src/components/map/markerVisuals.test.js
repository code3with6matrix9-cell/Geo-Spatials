import { describe, expect, it } from "vitest";
import {
  ACCOUNT_TYPE_MARKER_STYLES,
  buildClusterIcon,
  buildUserMarkerIcon,
  markerStyleForAccountType,
  toGoogleMapsIcon,
} from "./markerVisuals.js";

function decodeDataUri(url) {
  return decodeURIComponent(url.replace("data:image/svg+xml;charset=UTF-8,", ""));
}

describe("markerVisuals", () => {
  it("defines distinct shape, color, and letter styles for every account type", () => {
    const styles = Object.values(ACCOUNT_TYPE_MARKER_STYLES);
    expect(styles).toHaveLength(4);
    expect(new Set(styles.map((style) => style.shape)).size).toBe(4);
    expect(new Set(styles.map((style) => style.color)).size).toBe(4);
    expect(new Set(styles.map((style) => style.letter)).size).toBe(4);
    expect(markerStyleForAccountType("TRAINER").shape).toBe("pin");
    expect(markerStyleForAccountType("unknown").shape).toBe("circle");
  });

  it("builds account-specific svg marker icons with selected state support", () => {
    for (const accountType of Object.keys(ACCOUNT_TYPE_MARKER_STYLES)) {
      const style = ACCOUNT_TYPE_MARKER_STYLES[accountType];
      const icon = buildUserMarkerIcon(accountType);
      const svg = decodeDataUri(icon.url);

      expect(icon.url.startsWith("data:image/svg+xml;charset=UTF-8,")).toBe(true);
      expect(icon.width).toBe(40);
      expect(icon.height).toBe(40);
      expect(icon.accountType).toBe(accountType);
      expect(svg).toContain(style.color);
      expect(svg).toContain(style.letter);
      expect(svg).not.toContain("stroke-opacity=\"0.35\"");
    }

    const normal = buildUserMarkerIcon("LEARNER");
    const selected = buildUserMarkerIcon("LEARNER", { selected: true });
    expect(selected.selected).toBe(true);
    expect(selected.url).not.toBe(normal.url);
    expect(decodeDataUri(selected.url)).toContain("stroke-opacity=\"0.35\"");
  });

  it("builds cluster icons with the count label and caps very large counts", () => {
    const cluster = buildClusterIcon(12);
    expect(cluster.width).toBe(48);
    expect(cluster.height).toBe(48);
    expect(decodeDataUri(cluster.url)).toContain(">12<");
    expect(decodeDataUri(cluster.url)).toContain("12 profiles in this area");

    expect(decodeDataUri(buildClusterIcon(2300).url)).toContain(">999+<");
  });

  it("converts visual metadata to google.maps.Size and Point icons", () => {
    class FakeSize {
      constructor(width, height) {
        this.width = width;
        this.height = height;
      }
    }
    class FakePoint {
      constructor(x, y) {
        this.x = x;
        this.y = y;
      }
    }
    const visual = buildUserMarkerIcon("PARTNER");
    const icon = toGoogleMapsIcon(visual, {
      Size: FakeSize,
      Point: FakePoint,
    });

    expect(icon.url).toBe(visual.url);
    expect(icon.scaledSize).toEqual(new FakeSize(40, 40));
    expect(icon.anchor).toEqual(new FakePoint(20, 20));
    expect(toGoogleMapsIcon(visual, {})).toEqual({ url: visual.url });
  });
});
