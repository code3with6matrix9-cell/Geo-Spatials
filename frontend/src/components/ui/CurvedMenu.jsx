import React, { useEffect, useState } from "react";
import { AnimatePresence, motion } from "framer-motion";
import { Linkedin, Github, Instagram, Globe } from "lucide-react";
import "./curved-menu.css";

const navItems = [
  { heading: "About", href: "#about", subheading: "Discover GEOSPATIAlS" },
  { heading: "Information", href: "#info", subheading: "Learn about the platform" },
  { heading: "Technologies", href: "#tech", subheading: "Explore geospatial technologies" },
  { heading: "Who can join", href: "#who", subheading: "Learners, experts and partners" },
  { heading: "Package", href: "#package", subheading: "Explore our offerings" },
  { heading: "Academia", href: "#institutions", subheading: "Connect with academia" },
  { heading: "Contact", href: "#contact", subheading: "Get in touch" },
  { heading: "Gallery", href: "/gallery", subheading: "Events and community" },
  { heading: "Map", href: "/map", subheading: "Explore the geospatial community" },
];

const menuVariants = {
  initial: { x: "calc(100% + 110px)" },
  enter: { x: 0, transition: { duration: 0.75, ease: [0.76, 0, 0.24, 1] } },
  exit: { x: "calc(100% + 110px)", transition: { duration: 0.65, ease: [0.76, 0, 0.24, 1] } },
};

function Curve() {
  const [height, setHeight] = useState(900);
  useEffect(() => {
    const update = () => setHeight(window.innerHeight);
    update();
    window.addEventListener("resize", update);
    return () => window.removeEventListener("resize", update);
  }, []);

  const start = `M100 0 L100 0 L100 ${height} L100 ${height} Q-100 ${height / 2} 100 0`;
  const end = `M100 0 L100 0 L100 ${height} L100 ${height} Q100 ${height / 2} 100 0`;
  return (
    <svg className="gs-curved-edge" viewBox={`0 0 100 ${height}`} preserveAspectRatio="none" aria-hidden="true">
      <motion.path
        fill="#ffffff"
        initial={{ d: start }}
        animate={{ d: end }}
        exit={{ d: start }}
        transition={{ duration: 0.8, ease: [0.76, 0, 0.24, 1] }}
      />
    </svg>
  );
}

function MenuItem({ item, index, onNavigate }) {
  return (
    <motion.div
      className="gs-curved-menu-item"
      initial="rest"
      animate="rest"
      whileHover="hover"
      onClick={onNavigate}
    >
      <a href={item.href} className="gs-curved-menu-link">
        <span className="gs-curved-menu-number">{String(index + 1).padStart(2, "0")}</span>
        <span className="gs-curved-menu-label" aria-label={item.heading}>
          {item.heading.split("").map((letter, letterIndex) => (
            <motion.span
              key={`${letter}-${letterIndex}`}
              className="gs-curved-menu-letter"
              variants={{ rest: { y: 0 }, hover: { y: -5 } }}
              transition={{ type: "spring", stiffness: 350, damping: 18, delay: letterIndex * 0.012 }}
            >
              {letter === " " ? "\u00a0" : letter}
            </motion.span>
          ))}
        </span>
        <span className="gs-curved-menu-subtitle">{item.subheading}</span>
        <span className="gs-curved-menu-arrow" aria-hidden="true">↗</span>
      </a>
    </motion.div>
  );
}

export default function CurvedMenu() {
  const [isOpen, setIsOpen] = useState(false);

  useEffect(() => {
    const closeOnEscape = (event) => {
      if (event.key === "Escape") setIsOpen(false);
    };
    document.addEventListener("keydown", closeOnEscape);
    return () => document.removeEventListener("keydown", closeOnEscape);
  }, []);

  const closeMenu = () => setIsOpen(false);

  return (
    <>
      <button
        type="button"
        className={`gs-curved-toggle ${isOpen ? "is-open" : ""}`}
        aria-label={isOpen ? "Close navigation menu" : "Open navigation menu"}
        aria-expanded={isOpen}
        onClick={() => setIsOpen((open) => !open)}
      >
        <span /><span /><span />
      </button>

      <AnimatePresence>
        {isOpen && (
          <>
            <motion.button
              className="gs-curved-backdrop"
              aria-label="Close navigation menu"
              initial={{ opacity: 0 }}
              animate={{ opacity: 1 }}
              exit={{ opacity: 0 }}
              onClick={closeMenu}
            />
            <motion.aside
              className="gs-curved-panel"
              variants={menuVariants}
              initial="initial"
              animate="enter"
              exit="exit"
              aria-label="Main navigation"
            >
              <div className="gs-curved-panel-inner">
                <a href="#home" className="gs-curved-brand" onClick={closeMenu}>
                  <img src="/updated_image.png" alt="GEOSPATIAlS" />
                </a>
                <div className="gs-curved-kicker">Explore GEOSPATIAlS</div>
                <nav className="gs-curved-links">
                  {navItems.map((item, index) => (
                    <MenuItem key={item.href} item={item} index={index} onNavigate={closeMenu} />
                  ))}
                </nav>
                <a className="gs-curved-register" href="#register" data-open-register onClick={closeMenu}>
                  Register <span>↗</span>
                </a>
                <div className="gs-curved-footer">
                  <span>Connecting Government · Industry · Academia</span>
                  <div className="gs-curved-socials">
                    <a href="https://www.linkedin.com/company/remosens-innovations-metlab-llp/" target="_blank" rel="noreferrer" aria-label="LinkedIn"><Linkedin size={19} /></a>
                    <a href="https://www.instagram.com/" target="_blank" rel="noreferrer" aria-label="Instagram"><Instagram size={19} /></a>
                    <a href="https://github.com/" target="_blank" rel="noreferrer" aria-label="GitHub"><Github size={19} /></a>
                    <a href="https://geospatials.org/" target="_blank" rel="noreferrer" aria-label="Website"><Globe size={19} /></a>
                  </div>
                </div>
              </div>
              <Curve />
            </motion.aside>
          </>
        )}
      </AnimatePresence>
    </>
  );
}
