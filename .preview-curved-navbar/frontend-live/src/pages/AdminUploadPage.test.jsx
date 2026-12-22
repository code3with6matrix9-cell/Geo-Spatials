import { beforeEach, describe, expect, it, vi } from "vitest";
import { fireEvent, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { RouterProvider } from "../lib/router.jsx";
import AdminUploadPage from "./AdminUploadPage.jsx";

function jsonResponse(status, payload) {
  return {
    ok: status >= 200 && status < 300,
    status,
    json: async () => payload,
  };
}

function renderPage() {
  return render(
    <RouterProvider>
      <AdminUploadPage />
    </RouterProvider>,
  );
}

describe("AdminUploadPage", () => {
  beforeEach(() => {
    vi.stubGlobal("fetch", vi.fn());
  });

  it("bootstraps CSRF before login, includes cookies and CSRF on writes, then logs out", async () => {
    const user = userEvent.setup();
    fetch
      .mockResolvedValueOnce(jsonResponse(200, {
        headerName: "X-CSRF-TOKEN",
        token: "pre-login-token",
      }))
      .mockResolvedValueOnce(jsonResponse(200, {
        username: "admin",
        csrf: { headerName: "X-CSRF-TOKEN", token: "session-token" },
      }))
      .mockResolvedValueOnce(jsonResponse(201, { uploadedCount: 1 }))
      .mockResolvedValueOnce({ ok: true, status: 204, json: async () => ({}) });

    renderPage();
    await user.type(screen.getByLabelText("Username"), " admin ");
    await user.type(screen.getByLabelText("Password"), "password-value");
    await user.click(screen.getByRole("button", { name: "Log in" }));

    expect(await screen.findByText("Administrator session started.")).toBeInTheDocument();
    expect(fetch).toHaveBeenNthCalledWith(
      1,
      expect.stringMatching(/\/api\/v1\/admin\/session\/csrf$/),
      expect.objectContaining({ credentials: "include" }),
    );
    expect(fetch).toHaveBeenNthCalledWith(
      2,
      expect.stringMatching(/\/api\/v1\/admin\/session\/login$/),
      expect.objectContaining({
        method: "POST",
        credentials: "include",
        headers: expect.objectContaining({ "X-CSRF-TOKEN": "pre-login-token" }),
        body: JSON.stringify({ username: "admin", password: "password-value" }),
      }),
    );

    await user.type(screen.getByLabelText("Event name"), "Map workshop");
    const file = new File(["photo"], "workshop.png", { type: "image/png" });
    const fileInput = screen.getByLabelText("Choose images or documents");
    fireEvent.change(fileInput, { target: { files: [file] } });
    expect(fileInput.files).toHaveLength(1);
    fireEvent.submit(screen.getByRole("button", { name: "Upload files" }).closest("form"));

    expect(await screen.findByText(/1 file\(s\) uploaded successfully/)).toBeInTheDocument();
    expect(fetch).toHaveBeenNthCalledWith(
      3,
      expect.stringMatching(/\/api\/v1\/admin\/gallery\/upload$/),
      expect.objectContaining({
        method: "POST",
        credentials: "include",
        headers: { "X-CSRF-TOKEN": "session-token" },
        body: expect.any(FormData),
      }),
    );

    await user.click(screen.getByRole("button", { name: "Log out" }));
    expect(await screen.findByText("Administrator session ended.")).toBeInTheDocument();
    expect(fetch).toHaveBeenNthCalledWith(
      4,
      expect.stringMatching(/\/api\/v1\/admin\/session\/logout$/),
      expect.objectContaining({
        method: "POST",
        credentials: "include",
        headers: { "X-CSRF-TOKEN": "session-token" },
      }),
    );
    expect(screen.getByRole("button", { name: "Upload files" })).toBeDisabled();
  });

  it("does not submit admin writes after a failed login", async () => {
    const user = userEvent.setup();
    fetch
      .mockResolvedValueOnce(jsonResponse(200, {
        headerName: "X-CSRF-TOKEN",
        token: "pre-login-token",
      }))
      .mockResolvedValueOnce(jsonResponse(401, { message: "Sensitive backend detail" }));

    renderPage();
    await user.type(screen.getByLabelText("Username"), "admin");
    await user.type(screen.getByLabelText("Password"), "wrong-password");
    await user.click(screen.getByRole("button", { name: "Log in" }));

    expect(await screen.findByText("Admin authentication failed. Check the username and password."))
      .toBeInTheDocument();
    expect(fetch).toHaveBeenCalledTimes(2);
    expect(screen.getByRole("button", { name: "Upload files" })).toBeDisabled();
  });
});
