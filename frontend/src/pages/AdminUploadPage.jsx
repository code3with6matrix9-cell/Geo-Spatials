import { useRef, useState } from "react";
import SiteNav from "../components/SiteNav.jsx";
import SiteFooter from "../components/SiteFooter.jsx";

const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL || "http://localhost:8080").replace(/\/$/, "");
const API_ROOT = `${API_BASE_URL}/api/v1/admin/gallery`;
const SESSION_ROOT = `${API_BASE_URL}/api/v1/admin/session`;

async function startAdminSession(username, password) {
  const csrfResponse = await fetch(`${SESSION_ROOT}/csrf`, {
    credentials: "include",
    headers: { Accept: "application/json" },
  });
  const csrf = await readResponse(csrfResponse);

  const loginResponse = await fetch(`${SESSION_ROOT}/login`, {
    method: "POST",
    credentials: "include",
    headers: {
      Accept: "application/json",
      "Content-Type": "application/json",
      [csrf.headerName]: csrf.token,
    },
    body: JSON.stringify({ username: username.trim(), password }),
  });
  const session = await readResponse(loginResponse);
  return session.csrf;
}

async function readResponse(response) {
  const payload = await response.json().catch(() => ({}));
  if (!response.ok) {
    const message = response.status === 401 || response.status === 403
      ? "Admin authentication failed. Check the username and password."
      : payload.message || `Request failed (HTTP ${response.status}).`;
    throw new Error(message);
  }
  return payload;
}

export default function AdminUploadPage() {
  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [csrf, setCsrf] = useState(null);
  const [authenticated, setAuthenticated] = useState(false);
  const [eventName, setEventName] = useState("");
  const [files, setFiles] = useState([]);
  const fileInputRef = useRef(null);
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState("");
  const [error, setError] = useState(false);

  async function login(event) {
    event.preventDefault();
    setBusy(true); setMessage(""); setError(false);
    try {
      const sessionCsrf = await startAdminSession(username, password);
      setCsrf(sessionCsrf);
      setAuthenticated(true);
      setPassword("");
      setMessage("Administrator session started.");
    } catch (failure) {
      setError(true); setMessage(failure.message || "Admin authentication failed.");
    } finally { setBusy(false); }
  }

  async function upload(event) {
    event.preventDefault();
    setBusy(true); setMessage(""); setError(false);
    try {
      if (!authenticated || !csrf) throw new Error("Log in before uploading files.");
      if (!files.length) throw new Error("Choose at least one image or document.");
      const body = new FormData();
      body.append("eventName", eventName.trim());
      files.forEach((file) => body.append("files", file));
      const response = await fetch(`${API_ROOT}/upload`, {
        method: "POST",
        credentials: "include",
        headers: { [csrf.headerName]: csrf.token },
        body,
      });
      const result = await readResponse(response);
      setMessage(`${result.uploadedCount} file(s) uploaded successfully. Open the public Gallery to verify the images.`);
      setFiles([]);
      if (fileInputRef.current) fileInputRef.current.value = "";
    } catch (failure) {
      setError(true); setMessage(failure.message || "Upload failed.");
    } finally { setBusy(false); }
  }

  async function syncFiles() {
    setBusy(true); setMessage(""); setError(false);
    try {
      if (!authenticated || !csrf) throw new Error("Log in before syncing files.");
      const response = await fetch(`${API_ROOT}/sync`, {
        method: "POST",
        credentials: "include",
        headers: { [csrf.headerName]: csrf.token },
      });
      const result = await readResponse(response);
      setMessage(`Storage scan complete: ${result.scannedFiles} files scanned, ${result.insertedFiles} new records added, ${result.updatedFiles} records updated.`);
    } catch (failure) {
      setError(true); setMessage(failure.message || "Storage scan failed.");
    } finally { setBusy(false); }
  }

  async function logout() {
    setBusy(true); setMessage(""); setError(false);
    try {
      if (!csrf) throw new Error("No administrator session is active.");
      const response = await fetch(`${SESSION_ROOT}/logout`, {
        method: "POST",
        credentials: "include",
        headers: { [csrf.headerName]: csrf.token },
      });
      await readResponse(response);
      setCsrf(null);
      setAuthenticated(false);
      setMessage("Administrator session ended.");
    } catch (failure) {
      setError(true); setMessage(failure.message || "Logout failed.");
    } finally { setBusy(false); }
  }

  return (
    <>
      <SiteNav active="gallery" />
      <main className="gpage admin-upload-page">
        <div className="wrap admin-upload-wrap">
          <header className="g-head">
            <div className="eb"><b /> GEOSPATIALS ADMIN</div>
            <h1>Gallery file management</h1>
            <p className="g-sub">Upload event photos and documents to the Geo-Spatials VPS. Only administrators can use the upload and sync APIs.</p>
          </header>

          <section className="admin-upload-card" aria-label="Administrator session">
            <h2>Administrator session</h2>
            <p>Log in to create a short-lived administrator session. The session cookie is HttpOnly and the CSRF token is held only in memory.</p>
            <form onSubmit={login}>
            <div className="admin-upload-grid">
              <label>Username<input autoComplete="username" value={username} onChange={(event) => setUsername(event.target.value)} required disabled={authenticated} /></label>
              <label>Password<input type="password" autoComplete="current-password" value={password} onChange={(event) => setPassword(event.target.value)} required disabled={authenticated} /></label>
            </div>
              {!authenticated
                ? <button className="btn o" type="submit" disabled={busy}>{busy ? "Please wait…" : "Log in"}</button>
                : <button className="btn sm" type="button" onClick={logout} disabled={busy}>Log out</button>}
            </form>
          </section>

          <form className="admin-upload-card" onSubmit={upload}>
            <h2>Upload event files</h2>
            <fieldset disabled={!authenticated || busy}>
              <label>Event name<input value={eventName} onChange={(event) => setEventName(event.target.value)} placeholder="e.g. Delhi Government Workshop" maxLength={120} required /></label>
              <label>Choose images or documents<input ref={fileInputRef} type="file" multiple accept="image/jpeg,image/png,image/webp,image/gif,image/avif,.jpg,.jpeg,.png,.webp,.gif,.avif,.bmp,.pdf,.doc,.docx,.xls,.xlsx,.ppt,.pptx,.txt,.csv,.zip" onChange={(event) => setFiles(Array.from(event.target.files || []))} required /></label>
            </fieldset>
            <p className="admin-upload-hint">Images are public in the Gallery. Documents are stored privately and are not displayed to visitors. Maximum: 25 MB per file.</p>
            <button className="btn o" type="submit" disabled={!authenticated || busy}>{busy ? "Please wait…" : "Upload files"}</button>
            <button className="btn sm admin-sync-button" type="button" disabled={!authenticated || busy} onClick={syncFiles}>Index files copied through FileZilla</button>
            {message && <p className={error ? "admin-message error" : "admin-message success"} role="status">{message}</p>}
          </form>
          <div className="admin-upload-note">
            <strong>Already copied files with FileZilla?</strong> Keep them under <code>/app/uploads/gallery/&lt;event-folder&gt;/</code> on the backend storage mount, then enter your admin credentials and click “Index files copied through FileZilla”.
          </div>
        </div>
      </main>
      <SiteFooter />
    </>
  );
}
