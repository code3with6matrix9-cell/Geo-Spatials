import { fireEvent, render, screen } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";

const mocks = vi.hoisted(() => ({ map: { current: null } }));

vi.mock("@vis.gl/react-google-maps", () => ({
  useMap: () => mocks.map.current,
}));

import MapControls from "./MapControls.jsx";
import {
  DEFAULT_MAP_CENTER,
  DEFAULT_MAP_ZOOM,
} from "./mapConstants.js";

describe("MapControls", () => {
  let map;

  beforeEach(() => {
    map = {
      getZoom: vi.fn(() => 5),
      setZoom: vi.fn(),
      panTo: vi.fn(),
    };
    mocks.map.current = map;
  });

  it("zooms in, zooms out, and resets the view", () => {
    render(<MapControls containerRef={{ current: document.createElement("div") }} />);

    fireEvent.click(screen.getByRole("button", { name: "Zoom in" }));
    expect(map.setZoom).toHaveBeenLastCalledWith(6);

    fireEvent.click(screen.getByRole("button", { name: "Zoom out" }));
    expect(map.setZoom).toHaveBeenLastCalledWith(4);

    fireEvent.click(screen.getByRole("button", { name: "Reset map view" }));
    expect(map.panTo).toHaveBeenCalledWith(DEFAULT_MAP_CENTER);
    expect(map.setZoom).toHaveBeenLastCalledWith(DEFAULT_MAP_ZOOM);
  });

  it("requests fullscreen on the map container and reports unsupported browsers", () => {
    const container = document.createElement("div");
    container.requestFullscreen = vi.fn(() => Promise.resolve());
    const { rerender } = render(<MapControls containerRef={{ current: container }} />);

    fireEvent.click(screen.getByRole("button", { name: "Enter fullscreen" }));
    expect(container.requestFullscreen).toHaveBeenCalledTimes(1);

    const unsupported = document.createElement("div");
    rerender(<MapControls containerRef={{ current: unsupported }} />);
    fireEvent.click(screen.getByRole("button", { name: "Enter fullscreen" }));
    expect(screen.getByRole("status")).toHaveTextContent(
      "Fullscreen is not supported in this browser.",
    );
  });
});
