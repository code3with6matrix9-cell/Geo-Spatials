import { useEffect, useState } from "react";
import { useMap } from "@vis.gl/react-google-maps";
import {
  DEFAULT_MAP_CENTER,
  DEFAULT_MAP_ZOOM,
} from "./mapConstants.js";

export default function MapControls({ containerRef }) {
  const map = useMap();
  const [isFullscreen, setIsFullscreen] = useState(false);
  const [statusMessage, setStatusMessage] = useState("");

  useEffect(() => {
    const handleFullscreenChange = () => {
      setIsFullscreen(Boolean(document.fullscreenElement));
    };
    document.addEventListener("fullscreenchange", handleFullscreenChange);
    return () => {
      document.removeEventListener("fullscreenchange", handleFullscreenChange);
    };
  }, []);

  const zoomBy = (delta) => {
    if (!map) return;
    const current =
      typeof map.getZoom === "function" ? map.getZoom() : null;
    const base = Number.isFinite(current) ? current : DEFAULT_MAP_ZOOM;
    const next = Math.min(21, Math.max(1, base + delta));
    map.setZoom?.(next);
  };

  const resetView = () => {
    if (!map) return;
    map.panTo?.(DEFAULT_MAP_CENTER);
    map.setZoom?.(DEFAULT_MAP_ZOOM);
  };

  const toggleFullscreen = () => {
    const container = containerRef?.current;
    if (!container) return;

    if (document.fullscreenElement) {
      const exit = document.exitFullscreen;
      if (typeof exit === "function") {
        const result = exit.call(document);
        result?.catch?.(() => {});
      }
      return;
    }

    const request = container.requestFullscreen;
    if (typeof request !== "function") {
      setStatusMessage("Fullscreen is not supported in this browser.");
      return;
    }
    setStatusMessage("");
    const result = request.call(container);
    result?.catch?.(() => {
      setStatusMessage("Fullscreen could not be opened.");
    });
  };

  return (
    <div className="map-controls" aria-label="Map controls">
      <button
        type="button"
        className="map-control-btn"
        onClick={() => zoomBy(1)}
        aria-label="Zoom in"
        title="Zoom in"
      >
        +
      </button>
      <button
        type="button"
        className="map-control-btn"
        onClick={() => zoomBy(-1)}
        aria-label="Zoom out"
        title="Zoom out"
      >
        −
      </button>
      <button
        type="button"
        className="map-control-btn"
        onClick={resetView}
        aria-label="Reset map view"
        title="Reset map view"
      >
        ⟲
      </button>
      <button
        type="button"
        className="map-control-btn"
        onClick={toggleFullscreen}
        aria-label={isFullscreen ? "Exit fullscreen" : "Enter fullscreen"}
        aria-pressed={isFullscreen}
        title={isFullscreen ? "Exit fullscreen" : "Enter fullscreen"}
      >
        {isFullscreen ? "⤢" : "⛶"}
      </button>
      <span className="map-control-status" role="status" aria-live="polite">
        {statusMessage}
      </span>
    </div>
  );
}
