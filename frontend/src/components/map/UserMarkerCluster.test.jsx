import { act, render } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

const mocks = vi.hoisted(() => ({
  map: { current: null },
  apiLoaded: { current: true },
  clustererInstances: [],
  clearMarkers: vi.fn(),
  setMap: vi.fn(),
}));

vi.mock("@vis.gl/react-google-maps", () => ({
  useMap: () => mocks.map.current,
  useApiIsLoaded: () => mocks.apiLoaded.current,
}));

vi.mock("@googlemaps/markerclusterer", () => ({
  MarkerClusterer: class FakeMarkerClusterer {
    constructor(options) {
      this.options = options;
      this.clearMarkers = mocks.clearMarkers;
      this.setMap = mocks.setMap;
      mocks.clustererInstances.push(this);
    }
  },
}));

import UserMarkerCluster from "./UserMarkerCluster.jsx";

const USERS = [
  {
    publicId: "pub-1",
    displayName: "Asha Rao",
    accountType: "TRAINER",
    approximateLatitude: 19.75,
    approximateLongitude: 75.71,
  },
  {
    publicId: "pub-2",
    displayName: "Vikram Shah",
    accountType: "ACADEMIA",
    approximateLatitude: 13.08,
    approximateLongitude: 80.27,
  },
];

function setupGoogleMaps() {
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
  const instances = [];
  class FakeMarker {
    constructor(options) {
      this.options = options;
      this.listeners = {};
      this.setMap = vi.fn((map) => {
        this.map = map;
      });
      this.setIcon = vi.fn((icon) => {
        this.icon = icon;
      });
      this.setZIndex = vi.fn((zIndex) => {
        this.zIndex = zIndex;
      });
      instances.push(this);
    }

    addListener(event, handler) {
      this.listeners[event] = handler;
      const listener = {
        remove: vi.fn(() => {
          delete this.listeners[event];
        }),
      };
      this.listener = listener;
      return listener;
    }
  }
  globalThis.google = {
    maps: {
      Marker: FakeMarker,
      Size: FakeSize,
      Point: FakePoint,
    },
  };
  return { instances };
}

describe("UserMarkerCluster", () => {
  let googleState;
  const fakeMap = { id: "map-instance" };

  beforeEach(() => {
    googleState = setupGoogleMaps();
    mocks.map.current = fakeMap;
    mocks.apiLoaded.current = true;
    mocks.clustererInstances.length = 0;
    mocks.clearMarkers.mockClear();
    mocks.setMap.mockClear();
  });

  afterEach(() => {
    delete globalThis.google;
  });

  it("renders public markers at approximate coordinates and clusters them with the official clusterer", () => {
    const onSelectUser = vi.fn();
    render(
      <UserMarkerCluster users={USERS} onSelectUser={onSelectUser} />,
    );

    expect(googleState.instances).toHaveLength(2);
    expect(mocks.clustererInstances).toHaveLength(1);

    const [first, second] = googleState.instances;
    expect(first.options.position).toEqual({ lat: 19.75, lng: 75.71 });
    expect(second.options.position).toEqual({ lat: 13.08, lng: 80.27 });
    expect(first.options.title).toContain("Individual Trainer");
    expect(second.options.title).toContain("Academia");
    expect(first.options.icon.scaledSize.width).toBe(40);

    const clusterer = mocks.clustererInstances[0];
    expect(clusterer.options.map).toBe(fakeMap);
    expect(clusterer.options.markers).toEqual([first, second]);

    act(() => {
      first.listeners.click();
    });
    expect(onSelectUser).toHaveBeenCalledWith(USERS[0]);
  });

  it("updates selected marker icon and z-index without rebuilding markers", () => {
    const onSelectUser = vi.fn();
    const { rerender } = render(
      <UserMarkerCluster
        users={USERS}
        selectedPublicId=""
        onSelectUser={onSelectUser}
      />,
    );

    const [first, second] = googleState.instances;
    const originalFirstIcon = first.options.icon.url;
    expect(first.setZIndex).toHaveBeenLastCalledWith(1);

    rerender(
      <UserMarkerCluster
        users={USERS}
        selectedPublicId="pub-2"
        onSelectUser={onSelectUser}
      />,
    );

    expect(googleState.instances).toHaveLength(2);
    expect(first.setIcon).toHaveBeenCalled();
    expect(first.options.icon.url).toBe(originalFirstIcon);
    expect(second.setZIndex).toHaveBeenLastCalledWith(1000);
    expect(second.setIcon).toHaveBeenCalled();
  });

  it("use custom cluster renderer to show marker counts", () => {
    render(<UserMarkerCluster users={USERS} onSelectUser={vi.fn()} />);
    const clusterer = mocks.clustererInstances[0];
    const stats = {
      markers: { sum: 2 },
      clusters: { count: 1, markers: { mean: 2, sum: 2, min: 2, max: 2 } },
    };

    let clusterMarker;
    act(() => {
      clusterMarker = clusterer.options.renderer.render(
        { count: 7, position: { lat: 20, lng: 78 } },
        stats,
        fakeMap,
      );
    });

    expect(clusterMarker.options.position).toEqual({ lat: 20, lng: 78 });
    expect(clusterMarker.options.title).toBe(
      "7 community profiles in this area",
    );
    expect(clusterMarker.options.icon.scaledSize.width).toBe(48);
    expect(clusterMarker.options.zIndex).toBe(1007);
  });

  it("skips profiles without valid coordinates and renders no clusterer for an empty set", () => {
    const { rerender } = render(
      <UserMarkerCluster
        users={[
          { ...USERS[0], approximateLatitude: null, approximateLongitude: 75.71 },
        ]}
        onSelectUser={vi.fn()}
      />,
    );

    expect(googleState.instances).toHaveLength(0);
    expect(mocks.clustererInstances).toHaveLength(0);

    rerender(
      <UserMarkerCluster users={[]} onSelectUser={vi.fn()} />,
    );
    expect(mocks.clustererInstances).toHaveLength(0);
  });

  it("does not build markers until the Maps API is loaded", () => {
    mocks.apiLoaded.current = false;
    render(<UserMarkerCluster users={USERS} onSelectUser={vi.fn()} />);
    expect(googleState.instances).toHaveLength(0);
    expect(mocks.clustererInstances).toHaveLength(0);
  });

  it("removes listeners and clears cluster markers on unmount", () => {
    const { unmount } = render(
      <UserMarkerCluster users={USERS} onSelectUser={vi.fn()} />,
    );
    const [first, second] = googleState.instances;

    unmount();

    expect(first.listener.remove).toHaveBeenCalled();
    expect(second.listener.remove).toHaveBeenCalled();
    expect(first.setMap).toHaveBeenCalledWith(null);
    expect(second.setMap).toHaveBeenCalledWith(null);
    expect(mocks.clearMarkers).toHaveBeenCalled();
    expect(mocks.setMap).toHaveBeenCalledWith(null);
  });
});
