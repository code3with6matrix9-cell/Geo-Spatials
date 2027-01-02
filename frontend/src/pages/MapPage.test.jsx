import { act, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

const mocks = vi.hoisted(() => ({
  mapViewProps: { current: null },
  getMapUsers: vi.fn(),
  getMapFilters: vi.fn(),
  getMapUser: vi.fn(),
}));

vi.mock("../components/map/GoogleMapView.jsx", () => ({
  default: function FakeGoogleMapView(props) {
    mocks.mapViewProps.current = props;
    const users = Array.isArray(props.users) ? props.users : [];
    return (
      <div
        data-testid="google-map-view"
        data-selected={props.selectedUser?.publicId || ""}
        data-location={
          props.locationFocus
            ? `${props.locationFocus.latitude},${props.locationFocus.longitude}`
            : ""
        }
      >
        {users.map((user) => (
          <button
            key={user.publicId}
            type="button"
            onClick={() => props.onSelectUser?.(user)}
          >
            {`Marker ${user.displayName}`}
          </button>
        ))}
      </div>
    );
  },
}));

vi.mock("../services/mapService.js", () => ({
  getMapUsers: mocks.getMapUsers,
  getMapFilters: mocks.getMapFilters,
  getMapUser: mocks.getMapUser,
}));

import MapPage from "./MapPage.jsx";

const FILTERS = {
  accountTypes: ["LEARNER", "TRAINER", "PARTNER", "ACADEMIA"],
  countries: ["India"],
  states: [
    { country: "India", name: "Maharashtra" },
    { country: "India", name: "Tamil Nadu" },
  ],
  cities: [
    { country: "India", state: "Maharashtra", name: "Pune" },
    { country: "India", state: "Maharashtra", name: "Mumbai" },
    { country: "India", state: "Tamil Nadu", name: "Chennai" },
  ],
  technologies: ["GIS", "REMOTE_SENSING"],
};

const USERS = [
  {
    publicId: "pub-1",
    displayName: "Asha Rao",
    accountType: "TRAINER",
    approximateLatitude: 19.75,
    approximateLongitude: 75.71,
    country: "India",
    state: "Maharashtra",
    city: "Pune",
    designation: "Senior Trainer",
    organisationName: "Geo Org",
    description: "Teaches remote sensing.",
    technologies: ["GIS", "REMOTE_SENSING"],
    // Extra private fields must never be rendered by the public card.
    email: "asha.private@example.com",
    latitude: 18.5204,
    longitude: 73.8567,
  },
  {
    publicId: "pub-2",
    displayName: "Vikram Shah",
    accountType: "ACADEMIA",
    approximateLatitude: 13.08,
    approximateLongitude: 80.27,
    country: "India",
    state: "Tamil Nadu",
    city: "Chennai",
    designation: "DEAN_HOD",
    organisationName: "Test University",
    description: "Industry-academia collaboration.",
    technologies: [],
  },
];

const DEFAULT_PAGE = {
  users: USERS,
  page: 0,
  size: 20,
  totalElements: 2,
  totalPages: 1,
  hasMore: false,
};

function renderPage() {
  return render(<MapPage />);
}

describe("MapPage", () => {
  beforeEach(() => {
    mocks.mapViewProps.current = null;
    mocks.getMapUsers.mockReset();
    mocks.getMapFilters.mockReset();
    mocks.getMapUser.mockReset();
    mocks.getMapFilters.mockResolvedValue(FILTERS);
    mocks.getMapUsers.mockResolvedValue(DEFAULT_PAGE);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("shows loading then renders the privacy-safe map, matching count, markers and legend", async () => {
    let resolveUsers;
    mocks.getMapUsers.mockReturnValueOnce(
      new Promise((resolve) => {
        resolveUsers = resolve;
      }),
    );

    renderPage();

    expect(
      screen.getByRole("heading", { name: "Community discovery map" }),
    ).toBeInTheDocument();
    expect(screen.getByText("Loading community profiles…")).toBeInTheDocument();
    expect(screen.getByText("Loading profiles…")).toBeInTheDocument();
    expect(screen.getByText(/Privacy first/i)).toBeInTheDocument();

    await act(async () => {
      resolveUsers(DEFAULT_PAGE);
    });

    expect(await screen.findByText("2 profiles found")).toBeInTheDocument();
    expect(screen.getByText("Showing 1–2 of 2")).toBeInTheDocument();
    expect(
      screen.getByRole("button", { name: "Marker Asha Rao" }),
    ).toBeInTheDocument();
    expect(
      screen.getByLabelText("Account type legend"),
    ).toBeInTheDocument();
    expect(mocks.getMapUsers).toHaveBeenCalledWith(
      {
        accountType: "",
        country: "",
        state: "",
        city: "",
        technology: "",
        search: "",
        page: 0,
        size: 20,
      },
      { signal: expect.anything() },
    );
    expect(mocks.getMapUsers.mock.calls[0][0]).not.toHaveProperty("latitude");
    expect(mocks.getMapUsers.mock.calls[0][0]).not.toHaveProperty("longitude");
  });

  it("opens a public profile card on marker click and never renders private fields", async () => {
    renderPage();
    const marker = await screen.findByRole("button", {
      name: "Marker Asha Rao",
    });

    expect(
      screen.queryByRole("heading", { name: "Asha Rao" }),
    ).not.toBeInTheDocument();

    fireEvent.click(marker);

    expect(
      screen.getByRole("heading", { name: "Asha Rao" }),
    ).toBeInTheDocument();
    const card = screen.getByRole("complementary", {
      name: "Asha Rao",
    });
    expect(card).toHaveTextContent("Senior Trainer");
    expect(card).toHaveTextContent("Geo Org");
    expect(card).toHaveTextContent("Teaches remote sensing.");
    expect(card).toHaveTextContent("GIS and spatial analysis");
    expect(card).toHaveTextContent("Approximate location");
    expect(card).toHaveTextContent("Pune, Maharashtra, India");
    expect(
      screen.queryByText("asha.private@example.com"),
    ).not.toBeInTheDocument();
    expect(screen.queryByText(/18\.5204/)).not.toBeInTheDocument();
    expect(screen.queryByText(/73\.8567/)).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "Close profile card" }));
    expect(
      screen.queryByRole("heading", { name: "Asha Rao" }),
    ).not.toBeInTheDocument();
  });

  it("combines filters, filters cascading options, updates matching count, and clears all", async () => {
    const user = userEvent.setup();
    renderPage();
    await screen.findByRole("button", { name: "Marker Asha Rao" });

    await user.selectOptions(screen.getByLabelText("Account type"), "TRAINER");
    await user.selectOptions(screen.getByLabelText("Country"), "India");
    await user.selectOptions(
      screen.getByLabelText("State or union territory"),
      "Maharashtra",
    );
    await user.selectOptions(screen.getByLabelText("City"), "Pune");
    await user.selectOptions(screen.getByLabelText("Technology"), "GIS");

    await waitFor(() =>
      expect(mocks.getMapUsers).toHaveBeenLastCalledWith(
        expect.objectContaining({
          accountType: "TRAINER",
          country: "India",
          state: "Maharashtra",
          city: "Pune",
          technology: "GIS",
          page: 0,
          size: 20,
        }),
        expect.objectContaining({ signal: expect.anything() }),
      ),
    );
    expect(
      await screen.findByText("2 profiles found matching your filters"),
    ).toBeInTheDocument();

    // State/city lists are narrowed by the selected parent geography.
    const citySelect = screen.getByLabelText("City");
    expect(within(citySelect).getByRole("option", { name: "Pune" })).toBeInTheDocument();
    expect(
      within(citySelect).queryByRole("option", { name: "Chennai" }),
    ).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "Clear all filters" }));

    await waitFor(() =>
      expect(mocks.getMapUsers).toHaveBeenLastCalledWith(
        {
          accountType: "",
          country: "",
          state: "",
          city: "",
          technology: "",
          search: "",
          page: 0,
          size: 20,
        },
        expect.objectContaining({ signal: expect.anything() }),
      ),
    );
    expect(screen.getByLabelText("Account type")).toHaveValue("");
    expect(screen.getByLabelText("Country")).toHaveValue("");
    expect(screen.getByLabelText("Technology")).toHaveValue("");
  });

  it("debounces profile search and sends the trimmed search term", async () => {
    renderPage();
    await screen.findByRole("button", { name: "Marker Asha Rao" });
    mocks.getMapUsers.mockClear();

    fireEvent.change(screen.getByLabelText("Search profiles"), {
      target: { value: "Remote sensing" },
    });

    expect(mocks.getMapUsers).not.toHaveBeenCalled();

    await waitFor(
      () =>
        expect(mocks.getMapUsers).toHaveBeenCalledWith(
          expect.objectContaining({ search: "Remote sensing", page: 0 }),
          expect.objectContaining({ signal: expect.anything() }),
        ),
      { timeout: 1200 },
    );
    expect(mocks.getMapUsers).toHaveBeenCalledTimes(1);
  });

  it("supports bounded previous/next pagination", async () => {
    mocks.getMapUsers.mockImplementation((query) =>
      Promise.resolve({
        users: USERS,
        page: query.page,
        size: 20,
        totalElements: 41,
        totalPages: 3,
        hasMore: query.page < 2,
      }),
    );
    renderPage();

    expect(await screen.findByText("41 profiles found")).toBeInTheDocument();
    expect(screen.getByText("Showing 1–20 of 41")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Previous" })).toBeDisabled();
    expect(screen.getByRole("button", { name: "Next" })).toBeEnabled();

    fireEvent.click(screen.getByRole("button", { name: "Next" }));

    await waitFor(() =>
      expect(mocks.getMapUsers).toHaveBeenLastCalledWith(
        expect.objectContaining({ page: 1, size: 20 }),
        expect.anything(),
      ),
    );
    expect(await screen.findByText("Showing 21–40 of 41")).toBeInTheDocument();
    expect(screen.getByText("Page 2 of 3")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Previous" })).toBeEnabled();

    fireEvent.click(screen.getByRole("button", { name: "Previous" }));
    expect(await screen.findByText("Showing 1–20 of 41")).toBeInTheDocument();
  });

  it("guards refresh against duplicate in-flight requests", async () => {
    let resolveFirst;
    mocks.getMapUsers
      .mockReturnValueOnce(
        new Promise((resolve) => {
          resolveFirst = resolve;
        }),
      )
      .mockResolvedValue(DEFAULT_PAGE);

    renderPage();
    await waitFor(() => expect(mocks.getMapUsers).toHaveBeenCalledTimes(1));

    const refresh = screen.getByRole("button", { name: "Refresh" });
    expect(refresh).toBeDisabled();
    fireEvent.click(refresh);
    expect(mocks.getMapUsers).toHaveBeenCalledTimes(1);

    await act(async () => {
      resolveFirst(DEFAULT_PAGE);
    });
    await screen.findByText("2 profiles found");
    await waitFor(() => expect(refresh).toBeEnabled());

    fireEvent.click(refresh);
    await waitFor(() => expect(mocks.getMapUsers).toHaveBeenCalledTimes(2));
  });

  it("shows a data error state and retries", async () => {
    mocks.getMapUsers.mockRejectedValueOnce(new Error("Backend offline"));

    renderPage();

    expect(
      await screen.findByRole("heading", {
        name: "Community profiles unavailable",
      }),
    ).toBeInTheDocument();
    expect(screen.getByText("Backend offline")).toBeInTheDocument();
    expect(screen.getByText("Profiles unavailable")).toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "Try again" }));

    expect(await screen.findByText("2 profiles found")).toBeInTheDocument();
    expect(mocks.getMapUsers).toHaveBeenCalledTimes(2);
  });

  it("shows filter loading failure separately and retries filter options only", async () => {
    mocks.getMapFilters
      .mockRejectedValueOnce(new Error("Filters offline"))
      .mockResolvedValueOnce(FILTERS);

    renderPage();

    expect(await screen.findByText("Filters offline")).toBeInTheDocument();
    fireEvent.click(
      screen.getByRole("button", { name: "Retry filter options" }),
    );

    await waitFor(() => expect(mocks.getMapFilters).toHaveBeenCalledTimes(2));
    expect(await screen.findByRole("option", { name: "India" })).toBeInTheDocument();
  });

  it("shows empty states for no opt-in profiles and for filters with no matches", async () => {
    mocks.getMapUsers.mockImplementation(() =>
      Promise.resolve({
        users: [],
        page: 0,
        size: 20,
        totalElements: 0,
        totalPages: 0,
        hasMore: false,
      }),
    );

    renderPage();

    expect(
      await screen.findByRole("heading", { name: "No profiles on the map yet" }),
    ).toBeInTheDocument();
    expect(screen.getByText("0 profiles found")).toBeInTheDocument();

    fireEvent.change(screen.getByLabelText("Account type"), {
      target: { value: "PARTNER" },
    });

    expect(
      await screen.findByRole("heading", {
        name: "No profiles match these filters",
      }),
    ).toBeInTheDocument();
    expect(
      screen.getByText("0 profiles found matching your filters"),
    ).toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "Clear filters" }));
    expect(
      await screen.findByRole("heading", { name: "No profiles on the map yet" }),
    ).toBeInTheDocument();
  });

  it("centers on location only after explicit click using getCurrentPosition and never watchPosition", async () => {
    const getCurrentPosition = vi.fn((success) => {
      success({ coords: { latitude: 12.34, longitude: 56.78 } });
    });
    const watchPosition = vi.fn();
    const originalGeolocation = Object.getOwnPropertyDescriptor(
      navigator,
      "geolocation",
    );
    Object.defineProperty(navigator, "geolocation", {
      configurable: true,
      value: { getCurrentPosition, watchPosition },
    });

    try {
      renderPage();
      await screen.findByRole("button", { name: "Marker Asha Rao" });

      expect(getCurrentPosition).not.toHaveBeenCalled();
      expect(watchPosition).not.toHaveBeenCalled();

      fireEvent.click(
        screen.getByRole("button", { name: "Center on my location" }),
      );

      expect(getCurrentPosition).toHaveBeenCalledTimes(1);
      expect(watchPosition).not.toHaveBeenCalled();
      expect(
        await screen.findByText(/Centered on your location/i),
      ).toBeInTheDocument();
      expect(screen.getByTestId("google-map-view")).toHaveAttribute(
        "data-location",
        "12.34,56.78",
      );
      const lastQuery = mocks.getMapUsers.mock.calls.at(-1)[0];
      expect(lastQuery).not.toHaveProperty("latitude");
      expect(lastQuery).not.toHaveProperty("longitude");
    } finally {
      if (originalGeolocation) {
        Object.defineProperty(navigator, "geolocation", originalGeolocation);
      } else {
        delete navigator.geolocation;
      }
    }
  });

  it("handles denied browser location without blocking the map", async () => {
    const getCurrentPosition = vi.fn((_success, error) => {
      error({ code: 1 });
    });
    const watchPosition = vi.fn();
    const originalGeolocation = Object.getOwnPropertyDescriptor(
      navigator,
      "geolocation",
    );
    Object.defineProperty(navigator, "geolocation", {
      configurable: true,
      value: { getCurrentPosition, watchPosition },
    });

    try {
      renderPage();
      await screen.findByRole("button", { name: "Marker Asha Rao" });
      fireEvent.click(
        screen.getByRole("button", { name: "Center on my location" }),
      );

      expect(
        await screen.findByText(/Location permission was denied/i),
      ).toBeInTheDocument();
      expect(watchPosition).not.toHaveBeenCalled();
      expect(
        screen.getByRole("button", { name: "Marker Asha Rao" }),
      ).toBeInTheDocument();
    } finally {
      if (originalGeolocation) {
        Object.defineProperty(navigator, "geolocation", originalGeolocation);
      } else {
        delete navigator.geolocation;
      }
    }
  });

  it("aborts stale map requests when filters change rapidly", async () => {
    const signals = [];
    mocks.getMapUsers.mockImplementation((query, { signal }) => {
      signals.push({ query, signal });
      return new Promise((resolve, reject) => {
        signal.addEventListener("abort", () => {
          const error = new Error("aborted");
          error.name = "AbortError";
          reject(error);
        });
        if (query.accountType === "TRAINER") {
          resolve(DEFAULT_PAGE);
        }
      });
    });

    renderPage();
    await waitFor(() => expect(signals).toHaveLength(1));

    fireEvent.change(screen.getByLabelText("Account type"), {
      target: { value: "TRAINER" },
    });

    await waitFor(() => expect(signals).toHaveLength(2));
    expect(signals[0].signal.aborted).toBe(true);
    expect(signals[1].query.accountType).toBe("TRAINER");
    expect(
      await screen.findByRole("button", { name: "Marker Asha Rao" }),
    ).toBeInTheDocument();
  });

  it("toggles responsive filter panel state with accessible controls", async () => {
    renderPage();
    await screen.findByRole("button", { name: "Marker Asha Rao" });

    const toggle = screen.getByRole("button", { name: /^Filters/ });
    const panel = document.getElementById("map-filters");
    expect(toggle).toHaveAttribute("aria-expanded", "false");
    expect(panel).not.toHaveClass("is-open");

    fireEvent.click(toggle);
    expect(toggle).toHaveAttribute("aria-expanded", "true");
    expect(panel).toHaveClass("is-open");

    fireEvent.click(within(panel).getByRole("button", { name: "Close filters" }));
    expect(toggle).toHaveAttribute("aria-expanded", "false");
    expect(panel).not.toHaveClass("is-open");
  });
});
