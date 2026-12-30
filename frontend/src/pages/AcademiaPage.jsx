import academiaMarkup from "../pageFragments/AcademiaPage.html?raw";

export default function AcademiaPage() {
  return <main id="academia-page" dangerouslySetInnerHTML={{ __html: academiaMarkup }} />;
}
