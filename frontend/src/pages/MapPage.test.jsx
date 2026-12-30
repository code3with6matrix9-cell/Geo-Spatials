import { beforeEach, describe, expect, it, vi } from "vitest";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { RouterProvider } from "../lib/router.jsx";

const { maps, FakeMap, FakePopup } = vi.hoisted(() => {
  const maps = [];

  class FakeMap {
    constructor(options) {
      this.options = options;
      this.sources = {};
      this.layers = [];
      this.controls = [];
      this.listeners = [];
      this.resizeCount = 0;
      this.removed = false;
      maps.push(this);
    }

    addControl(control, position) {
      this.controls.push({ control, position });
    }

    addSource(id, source) {
      const entry = {
        ...source,
        data: source.data,
        setData: vi.fn((next) => {
          entry.data = next;
        }),
      };
      this.sources[id] = entry;
    }

    addLayer(layer) {
      this.layers.push(layer);
    }

    getSource(id) {
      return this.sources[id] ?? null;
    }

    getCanvas() {
      return { style: {} };
    }

    once(event, handler) {
      this.onceHandlers = this.onceHandlers || {};
      this.onceHandlers[event] = handler;
      if (event === "load") {
        setTimeout(() => {
          if (this.onceHandlers?.load) this.onceHandlers.load();
        }, 0);
      }
    }

    on(event, layerOrHandler, maybeHandler) {
      this.listeners.push({ event, layerOrHandler, maybeHandler });
    }

    resize() {
      this.resizeCount += 1;
    }

    remove() {
      this.removed = true;
    }
  }

  class FakePopup {
    setLngLat() {
      return this;
    }

    setDOMContent() {
      return this;
    }

    addTo() {
      return this;
    }
  }

  return { maps, FakeMap, FakePopup };
});

vi.mock("maplibre-gl", () => ({
  Map: FakeMap,
  NavigationControl: class {},
  ScaleControl: class {},
  Popup: FakePopup,
  setWorkerUrl: vi.fn(),
}));

vi.mock("maplibre-gl/dist/maplibre-gl-worker.mjs?url", () => ({
  default: "mock-maplibre-worker.mjs",
}));

vi.mock("../services/mapService.js", () => ({
  getCommunityAggregates: vi.fn(),
  getFilterOptions: vi.fn(),
}));

import MapPage from "./MapPage.jsx";
import { getCommunityAggregates, getFilterOptions } from "../services/mapService.js";

const SAMPLE_GROUP = {
  country: { id: "IN", name: "India" },
  state: null,
  latitude: 22.35,
  longitude: 78.66,
  countBand: "10-24",
  categories: [{ role: "LEARNER", countBand: "5-9" }],
};

function renderPage() {
  return render(
    <RouterProvider>
      <MapPage />
    </RouterProvider>,
  );
}

describe("MapPage", () => {
  beforeEach(() => {
    maps.length = 0;
    vi.clearAllMocks();

    getFilterOptions.mockResolvedValue({
      countries: [{ id: "IN", name: "India" }],
      states: [],
    });
    getCommunityAggregates.mockResolvedValue({
      level: "COUNTRY",
      snapshotAt: "2026-05-01T10:00:00Z",
      groups: [SAMPLE_GROUP],
      suppression: { belowThreshold: 0 },
    });
  });

  it("shows the empty state when no privacy-safe aggregate exists", async () => {
    getCommunityAggregates.mockResolvedValue({
      level: "COUNTRY",
      groups: [],
      suppression: { belowThreshold: 4 },
    });

    renderPage();

    expect(
      await screen.findByText("No privacy-safe community data yet"),
    ).toBeInTheDocument();
    expect(getFilterOptions).toHaveBeenCalledTimes(1);
  });

  it("renders filter options and writes aggregate features into the map", async () => {
    renderPage();

    expect(await screen.findByRole("option", { name: "India" })).toBeInTheDocument();

    await waitFor(() => {
      const source = maps[0].getSource("community-aggregates");
      expect(source).not.toBeNull();
      expect(source.data.features).toHaveLength(1);
    });

    const source = maps[0].getSource("community-aggregates");
    const [feature] = source.data.features;
    expect(feature.geometry.coordinates).toEqual([78.66, 22.35]);
    expect(feature.properties.band).toBe("10-24");
    expect(feature.properties.categories).toBe("LEARNER: 5-9");
    expect(maps[0].layers.map((layer) => layer.id)).toEqual([
      "community-aggregates-circle",
      "community-aggregates-label",
    ]);
  });

  it("shows an error and retries the aggregate request", async () => {
    getCommunityAggregates
      .mockRejectedValueOnce(new Error("Backend offline"))
      .mockResolvedValue({ level: "COUNTRY", groups: [] });

    renderPage();

    expect(await screen.findByText("Community data unavailable")).toBeInTheDocument();
    expect(screen.getByText("Backend offline")).toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "Try again" }));

    expect(
      await screen.findByText("No privacy-safe community data yet"),
    ).toBeInTheDocument();
    expect(getCommunityAggregates).toHaveBeenCalledTimes(2);
  });

  it("sends the selected country and reloads its states", async () => {
    getFilterOptions.mockImplementation(({ country }) =>
      Promise.resolve({
        countries: [{ id: "IN", name: "India" }],
        states: country === "IN" ? [{ id: "UP", name: "Uttar Pradesh" }] : [],
      }),
    );

    renderPage();

    const countrySelect = await screen.findByLabelText("Country");
    fireEvent.change(countrySelect, { target: { value: "IN" } });

    await waitFor(() =>
      expect(getCommunityAggregates).toHaveBeenCalledWith(
        expect.objectContaining({ country: "IN" }),
      ),
    );
    expect(
      await screen.findByRole("option", { name: "Uttar Pradesh" }),
    ).toBeInTheDocument();
    expect(screen.getByLabelText("State or union territory")).not.toBeDisabled();
  });

  it("aborts a stale aggregate request when the category changes", async () => {
    getCommunityAggregates.mockImplementation(
      ({ signal }) =>
        new Promise((resolve, reject) => {
          signal.addEventListener("abort", () => {
            const error = new Error("aborted");
            error.name = "AbortError";
            reject(error);
          });
        }),
    );

    renderPage();

    await waitFor(() => expect(getCommunityAggregates).toHaveBeenCalledTimes(1));
    const firstSignal = getCommunityAggregates.mock.calls[0][0].signal;

    fireEvent.click(screen.getByLabelText("Experts"));

    await waitFor(() => expect(getCommunityAggregates).toHaveBeenCalledTimes(2));
    expect(firstSignal.aborted).toBe(true);
    expect(screen.getByLabelText("Experts")).toBeChecked();
  });

  it("removes the MapLibre instance on unmount", async () => {
    const { unmount } = renderPage();

    await waitFor(() => expect(maps).toHaveLength(1));
    expect(maps[0].removed).toBe(false);

    unmount();

    expect(maps[0].removed).toBe(true);
  });
});
