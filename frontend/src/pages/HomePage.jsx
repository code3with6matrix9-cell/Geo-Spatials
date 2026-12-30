import homeMarkup from "../pageFragments/HomePage.html?raw";

export default function HomePage() {
  return <div id="legacy-home" dangerouslySetInnerHTML={{ __html: homeMarkup }} />;
}
