import { describe, expect, it } from "vitest";
import { matchRoute } from "./router.jsx";

describe("matchRoute", () => {
  it("matches the top-level routes served by the app", () => {
    expect(matchRoute("/")).toEqual({ name: "home" });
    expect(matchRoute("/gallery")).toEqual({ name: "gallery" });
    expect(matchRoute("/map")).toEqual({ name: "map" });
    expect(matchRoute("/admin/upload")).toEqual({ name: "admin-upload" });
    expect(matchRoute("/profile/complete")).toEqual({ name: "profile-complete" });
  });

  it("ignores a trailing slash", () => {
    expect(matchRoute("/gallery/")).toEqual({ name: "gallery" });
    expect(matchRoute("/map/")).toEqual({ name: "map" });
    expect(matchRoute("/admin/upload/")).toEqual({ name: "admin-upload" });
    expect(matchRoute("/profile/complete/")).toEqual({ name: "profile-complete" });
  });

  it("matches gallery event slugs and decodes them", () => {
    expect(matchRoute("/gallery/geospatial-summit")).toEqual({
      name: "event",
      slug: "geospatial-summit",
    });
    expect(matchRoute("/gallery/hello%20world")).toEqual({
      name: "event",
      slug: "hello world",
    });
  });

  it("falls back to not-found for unknown or nested paths", () => {
    expect(matchRoute("/unknown")).toEqual({ name: "not-found" });
    expect(matchRoute("/gallery/a/b")).toEqual({ name: "not-found" });
    expect(matchRoute("/map/extra")).toEqual({ name: "not-found" });
  });
});
