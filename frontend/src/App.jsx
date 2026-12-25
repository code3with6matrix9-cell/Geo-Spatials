import { lazy, Suspense, useEffect, useRef } from "react";
import registrationModalMarkup from "./registrationModal.html?raw";
import { RouterProvider, matchRoute, useRoute } from "./lib/router.jsx";
import CurvedMenu from "./components/ui/CurvedMenu.jsx";
import HomePage from "./pages/HomePage.jsx";
import TechnologiesPage from "./pages/TechnologiesPage.jsx";
import AcademiaPage from "./pages/AcademiaPage.jsx";
import ContactPage from "./pages/ContactPage.jsx";
import GalleryPage from "./pages/GalleryPage.jsx";
import EventGalleryPage from "./pages/EventGalleryPage.jsx";
import NotFoundPage from "./pages/NotFoundPage.jsx";
import AdminUploadPage from "./pages/AdminUploadPage.jsx";
import "./style.css";
import "./institutionPackage.css";
import "./partnerSection.css";
import "./registrationSection.css";
import "./gallery.css";
import "./admin-upload.css";
import "./map.css";

const MapPage = lazy(() => import("./pages/MapPage.jsx"));

const API_BASE_URL = (
  import.meta.env.VITE_API_BASE_URL ||
  "http://localhost:8080"
).replace(/\/$/, "");

/** Captured before any route changes the document title. */
const HOME_TITLE = document.title;

function scrollToHash(hash) {
  let target = null;
  try {
    target = hash ? document.querySelector(hash) : null;
  } catch {
    target = null; // malformed selector, treat as a plain scroll to top
  }
  if (target) target.scrollIntoView({ behavior: "smooth", block: "start" });
}

function Site() {
  const { pathname, hash, homeScroll } = useRoute();
  const route = matchRoute(pathname);
  const contentRef = useRef(null);
  const registrationReadyRef = useRef(null);

  useEffect(() => {
    window.GEOSPATIALS_API_BASE = API_BASE_URL.replace(/\/$/, "");

    if (window.__geospatialsRegistrationInitialized) {
      registrationReadyRef.current = Promise.resolve();
      return;
    }

    const loadClassicScript = (src) =>
      new Promise((resolve, reject) => {
        const script = document.createElement("script");
        script.src = src;
        script.async = false;
        script.onload = () => resolve(script);
        script.onerror = () => reject(new Error(`Failed to load ${src}`));
        document.body.appendChild(script);
      });

    registrationReadyRef.current = loadClassicScript("/legacy/registration.js").catch((error) => {
      console.error("GEOSPATIALS registration initialization failed:", error);
    });
  }, []);

  useEffect(() => {
    let cancelled = false;
    const script = document.createElement("script");
    script.src = `/legacy/site.js?v=${encodeURIComponent(pathname)}`;
    script.async = false;

    const enhanceAfterLoad = async () => {
      await registrationReadyRef.current;
      if (!cancelled && typeof window.GEOSPATIALS_ENHANCE_MEDIA === "function") {
        window.GEOSPATIALS_ENHANCE_MEDIA();
      }
    };

    script.onload = enhanceAfterLoad;
    script.onerror = () => console.error("GEOSPATIALS legacy script failed to load");
    document.body.appendChild(script);

    return () => {
      cancelled = true;
      script.remove();
    };
  }, [pathname]);

  // Route changes: restore the visitor's position when returning home, scroll
  // to linked sections, otherwise start at the top.
  useEffect(() => {
    if (route.name === "home") {
      if (hash) {
        const timer = window.setTimeout(() => scrollToHash(hash), 90);
        return () => window.clearTimeout(timer);
      }
      const saved = homeScroll.current || 0;
      const frame = requestAnimationFrame(() => {
        window.scrollTo({ top: saved, behavior: "instant" });
      });
      return () => cancelAnimationFrame(frame);
    }

    const frame = requestAnimationFrame(() => {
      window.scrollTo({ top: 0, behavior: "instant" });
    });
    return () => cancelAnimationFrame(frame);
  }, [pathname, hash]);

  // Only the home page owns the document title here; Gallery routes set their
  // own titles inside their components.
  useEffect(() => {
    if (route.name === "home") document.title = HOME_TITLE;
  }, [route.name]);

  useEffect(() => {
    const titles = {
      technologies: "GEOSPATIALS | Technologies",
      academia: "GEOSPATIALS | Academia",
      contact: "GEOSPATIALS | Contact",
      gallery: "GEOSPATIALS | Gallery",
      map: "GEOSPATIALS | Community Map",
    };
    if (titles[route.name]) document.title = titles[route.name];

    const descriptions = {
      home: "GEOSPATIALS connects learners, experts and industry across geospatial education and careers.",
      technologies: "Explore geospatial technologies, GIS, remote sensing, drones, LiDAR and GeoAI.",
      academia: "Discover GEOSPATIALS academic partnerships, labs, accreditation and academic credits.",
      contact: "Contact GEOSPATIALS about programs, partnerships, registration and expert opportunities.",
      gallery: "Browse GEOSPATIALS events and community galleries.",
      map: "Explore the GEOSPATIALS Community Map.",
    };
    let meta = document.querySelector('meta[name="description"]');
    if (!meta) {
      meta = document.createElement("meta");
      meta.setAttribute("name", "description");
      document.head.appendChild(meta);
    }
    meta.setAttribute("content", descriptions[route.name] || descriptions.home);
  }, [route.name]);

  return (
    <>
      <CurvedMenu />
      {["home", "technologies", "academia", "contact", "not-found", "admin-upload"].includes(route.name) && (
        <div className="aur" aria-hidden="true">
          <i />
          <i />
          <i />
          <u className="sd a" />
          <u className="sd b" />
          <u className="sd c" />
          <u className="sd d" />
        </div>
      )}
      {route.name === "home" && <HomePage />}
      {route.name === "technologies" && <TechnologiesPage />}
      {route.name === "academia" && <AcademiaPage />}
      {route.name === "contact" && <ContactPage />}

      {/* Always mounted so Register works from every route. */}
      <div
        id="legacy-registration-modal"
        dangerouslySetInnerHTML={{ __html: registrationModalMarkup }}
      />

      {route.name === "gallery" && <GalleryPage />}
      {route.name === "event" && <EventGalleryPage slug={route.slug} />}
      {route.name === "map" && (
        <Suspense fallback={<main className="mpage"><div className="wrap"><p role="status">Loading Community Map…</p></div></main>}>
          <MapPage />
        </Suspense>
      )}
      {route.name === "admin-upload" && <AdminUploadPage />}
      {route.name === "not-found" && <NotFoundPage />}
      <div id="legacy-runtime-fallbacks" hidden>
        <span id="yr" />
        <a id="mail" />
        <div id="r1" /><div id="r2" /><div id="techg" /><div id="wch" />
        <div id="pkg" /><div id="pil" /><div id="trust" />
        <div id="nl" /><button id="mt" type="button" /><div id="pb" /><div id="wm" />
        <section id="home" /><section id="register" /><div id="vt-panel" />
      </div>
    </>
  );
}

export default function App() {
  return (
    <RouterProvider>
      <Site />
    </RouterProvider>
  );
}
