import contactMarkup from "../pageFragments/ContactPage.html?raw";

export default function ContactPage() {
  return <main id="contact-page" dangerouslySetInnerHTML={{ __html: contactMarkup }} />;
}
