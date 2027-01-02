import { act, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

const mocks = vi.hoisted(() => ({
  apiProviderProps: { current: null },
  mapProps: { current: null },
  fakeMap: { current: null },
}));

vi.mock("@vis.gl/react-google-maps", () => ({
  APIProvider: ({ children, ...props }) => {
    mocks.apiProviderProps.current = props;
    return <div data-testid="api-provider">{children}</div>;
  },
  Map: ({ children, ...props }) => {
    mocks.mapProps.current = props;
    return <div data-testid="google-map">{children}</div>;
  },
  MapControl: ({ children }) => (
    <div data-testid="map-control">{children}</div>
  ),
  ControlPosition: { RIGHT_TOP: 7 },
  useMap: () => mocks.fakeMap.current,
  useApiIsLoaded: () => true,
}));

import GoogleMapView from "./GoogleMapView.jsx";
import {
  DEFAULT_MAP_CENTER,
  DEFAULT_MAP_ZOOM,
} from "./mapConstants.js";

describe("GoogleMapView", () => {
  beforeEach(() => {
    mocks.apiProviderProps.current = null;
    mocks.mapProps.current = null;
    mocks.fakeMap.current = null;
  });

  afterEach(() => {
    vi.unstubAllEnvs();
  });

  it("shows a clear configuration error when VITE_GOOGLE_MAPS_API_KEY is missing", () => {
    vi.stubEnv("VITE_GOOGLE_MAPS_API_KEY", "");

    render(<GoogleMapView />);

    expect(
      screen.getByRole("heading", { name: "Google Maps is not configured" }),
    ).toBeInTheDocument();
    expect(screen.getByText("VITE_GOOGLE_MAPS_API_KEY")).toBeInTheDocument();
    expect(screen.queryByTestId("api-provider")).not.toBeInTheDocument();
    expect(mocks.apiProviderProps.current).toBeNull();
  });

  it("initializes the official Google Maps React components with the env key and custom controls", () => {
    vi.stubEnv("VITE_GOOGLE_MAPS_API_KEY", "  test-browser-key  ");

    render(<GoogleMapView users={[]} onSelectUser={vi.fn()} />);

    expect(mocks.apiProviderProps.current.apiKey).toBe("test-browser-key");
    expect(mocks.apiProviderProps.current.libraries).toContain("marker");
    expect(mocks.mapProps.current.defaultCenter).toEqual(DEFAULT_MAP_CENTER);
    expect(mocks.mapProps.current.defaultZoom).toBe(DEFAULT_MAP_ZOOM);
    expect(mocks.mapProps.current.gestureHandling).toBe("greedy");
    expect(mocks.mapProps.current.disableDefaultUI).toBe(true);
    expect(screen.getByTestId("google-map")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Zoom in" })).toBeInTheDocument();
    expect(
      screen.getByRole("button", { name: "Enter fullscreen" }),
    ).toBeInTheDocument();
  });

  it("shows map loading and initialization failure states without leaking raw errors", () => {
    render(<GoogleMapView apiKey="test-key" />);

    expect(screen.getByText("Loading Google Map…")).toBeInTheDocument();

    act(() => {
      mocks.apiProviderProps.current.onError(
        new Error("https://maps.example/?key=secret-test-key"),
      );
    });

    expect(screen.getByText("Google Map unavailable")).toBeInTheDocument();
    expect(
      screen.getByText(/Check the Maps API key restrictions, billing/i),
    ).toBeInTheDocument();
    expect(screen.queryByText(/secret-test-key/)).not.toBeInTheDocument();
  });

  it("clears the loading overlay after the API reports load", () => {
    render(<GoogleMapView apiKey="test-key" />);
    expect(screen.getByText("Loading Google Map…")).toBeInTheDocument();

    act(() => {
      mocks.apiProviderProps.current.onLoad();
    });

    expect(screen.queryByText("Loading Google Map…")).not.toBeInTheDocument();
  });
});
