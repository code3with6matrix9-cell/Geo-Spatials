import { act, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { RouterProvider } from "../../lib/router.jsx";
import CurvedMenu from "./CurvedMenu.jsx";

function renderMenu(initialPath = "/technologies") {
  window.history.replaceState({}, "", initialPath);
  return render(
    <RouterProvider>
      <CurvedMenu />
    </RouterProvider>,
  );
}

describe("CurvedMenu scroll home logo", () => {
  beforeEach(() => {
    vi.useFakeTimers();
    Object.defineProperty(window, "scrollY", { value: 0, writable: true, configurable: true });
    window.scrollTo = vi.fn();
  });

  afterEach(() => {
    vi.useRealTimers();
    window.history.replaceState({}, "", "/");
  });

  it("stays hidden until the user scrolls, then hides when scrolling stops", () => {
    const { container } = renderMenu("/technologies");

    const logo = container.querySelector(".gs-scroll-home-logo");
    expect(logo).toHaveAttribute("href", "/");
    expect(logo).toHaveAttribute("aria-hidden", "true");
    expect(logo).not.toHaveClass("is-visible");

    act(() => {
      vi.advanceTimersByTime(250);
      window.scrollY = 240;
      window.dispatchEvent(new Event("scroll"));
    });
    expect(logo).toHaveClass("is-visible");
    expect(screen.getByRole("link", { name: "Go to home page" })).toBe(logo);

    act(() => {
      vi.advanceTimersByTime(900);
    });
    expect(logo).not.toHaveClass("is-visible");
    expect(logo).toHaveAttribute("aria-hidden", "true");
  });

  it("stays visible while hovered and hides after mouse leaves", () => {
    const { container } = renderMenu("/academia");

    const logo = container.querySelector(".gs-scroll-home-logo");
    act(() => {
      vi.advanceTimersByTime(250);
      window.scrollY = 180;
      window.dispatchEvent(new Event("scroll"));
    });
    expect(logo).toHaveClass("is-visible");

    fireEvent.mouseEnter(logo);
    act(() => {
      vi.advanceTimersByTime(1500);
    });
    expect(logo).toHaveClass("is-visible");

    fireEvent.mouseLeave(logo);
    act(() => {
      vi.advanceTimersByTime(450);
    });
    expect(logo).not.toHaveClass("is-visible");
  });

  it("navigates to the home page when clicked and hides when menu opens", () => {
    const { container } = renderMenu("/contact");

    const logo = container.querySelector(".gs-scroll-home-logo");
    act(() => {
      vi.advanceTimersByTime(250);
      window.scrollY = 300;
      window.dispatchEvent(new Event("scroll"));
    });
    expect(logo).toHaveClass("is-visible");

    fireEvent.click(screen.getByRole("button", { name: "Open navigation menu" }));
    expect(logo).not.toHaveClass("is-visible");

    fireEvent.click(screen.getAllByRole("button", { name: "Close navigation menu" })[0]);
    expect(logo).toHaveClass("is-visible");

    fireEvent.click(logo);
    expect(window.location.pathname).toBe("/");
  });
});
