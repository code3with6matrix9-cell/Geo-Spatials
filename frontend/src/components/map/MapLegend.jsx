import { ACCOUNT_TYPE_MARKER_STYLES } from "./markerVisuals.js";

export default function MapLegend() {
  return (
    <div className="map-legend" aria-label="Account type legend">
      <h2>Marker legend</h2>
      <ul>
        {Object.entries(ACCOUNT_TYPE_MARKER_STYLES).map(([accountType, style]) => (
          <li key={accountType}>
            <span
              className={`marker-swatch marker-swatch--${style.shape}`}
              style={{ backgroundColor: style.color }}
              aria-hidden="true"
            >
              <span className="marker-swatch-glyph">{style.letter}</span>
            </span>
            <span>{style.label}</span>
          </li>
        ))}
      </ul>
    </div>
  );
}
