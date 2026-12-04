import { useRef, useState } from "react";
import SiteNav from "../components/SiteNav.jsx";
import SiteFooter from "../components/SiteFooter.jsx";

const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL || "http://localhost:8080").replace(/\/$/, "");
const API_ROOT = `${API_BASE_URL}/api/v1/admin/gallery`;

function basicToken(username, password) {
  const bytes = new TextEncoder().encode(`${username}:${password}`);
  let binary = "";
  bytes.forEach((byte) => { binary += String.fromCharCode(byte); });
  return btoa(binary);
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
  const [eventName, setEventName] = useState("");
  const [files, setFiles] = useState([]);
  const fileInputRef = useRef(null);
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState("");
  const [error, setError] = useState(false);

  const authorization = () => `Basic ${basicToken(username.trim(), password)}`;

  async function upload(event) {
    event.preventDefault();
    setBusy(true); setMessage(""); setError(false);
    try {
      if (!files.length) throw new Error("Choose at least one image or document.");
      const body = new FormData();
      body.append("eventName", eventName.trim());
      files.forEach((file) => body.append("files", file));
      const response = await fetch(`${API_ROOT}/upload`, {
        method: "POST",
        headers: { Authorization: authorization() },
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
      const response = await fetch(`${API_ROOT}/sync`, {
        method: "POST",
        headers: { Authorization: authorization() },
      });
      const result = await readResponse(response);
      setMessage(`Storage scan complete: ${result.scannedFiles} files scanned, ${result.insertedFiles} new records added, ${result.updatedFiles} records updated.`);
    } catch (failure) {
      setError(true); setMessage(failure.message || "Storage scan failed.");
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

          <form className="admin-upload-card" onSubmit={upload}>
            <h2>Administrator credentials</h2>
            <p>Credentials are sent over HTTPS for this request only. They are not saved in browser storage.</p>
            <div className="admin-upload-grid">
              <label>Username<input autoComplete="username" value={username} onChange={(event) => setUsername(event.target.value)} required /></label>
              <label>Password<input type="password" autoComplete="current-password" value={password} onChange={(event) => setPassword(event.target.value)} required /></label>
            </div>
            <hr />
            <h2>Upload event files</h2>
            <label>Event name<input value={eventName} onChange={(event) => setEventName(event.target.value)} placeholder="e.g. Delhi Government Workshop" maxLength={120} required /></label>
            <label>Choose images or documents<input ref={fileInputRef} type="file" multiple accept="image/jpeg,image/png,image/webp,image/gif,image/avif,.jpg,.jpeg,.png,.webp,.gif,.avif,.bmp,.pdf,.doc,.docx,.xls,.xlsx,.ppt,.pptx,.txt,.csv,.zip" onChange={(event) => setFiles(Array.from(event.target.files || []))} required /></label>
            <p className="admin-upload-hint">Images are public in the Gallery. Documents are stored privately and are not displayed to visitors. Maximum: 25 MB per file.</p>
            <button className="btn o" type="submit" disabled={busy}>{busy ? "Please wait…" : "Upload files"}</button>
            <button className="btn sm admin-sync-button" type="button" disabled={busy} onClick={syncFiles}>Index files copied through FileZilla</button>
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
