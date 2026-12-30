import technologiesMarkup from "../pageFragments/TechnologiesPage.html?raw";

export default function TechnologiesPage() {
  return <main id="technologies-page" dangerouslySetInnerHTML={{ __html: technologiesMarkup }} />;
}
