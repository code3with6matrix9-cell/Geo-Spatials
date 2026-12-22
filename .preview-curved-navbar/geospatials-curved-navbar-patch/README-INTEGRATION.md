# GEOSPATIAlS Curved Navigation integration patch

This patch is adapted to the existing GEOSPATIAlS frontend architecture: React + JavaScript + Vite. It does not introduce Next.js, TypeScript, Tailwind, or shadcn because the existing frontend does not use those technologies.

## Files
- `frontend/src/components/ui/CurvedMenu.jsx` — curved slide-in navigation component (JavaScript/JSX)
- `frontend/src/components/ui/curved-menu.css` — scoped styles
- `frontend/src/App.jsx` — mounts the new menu
- `frontend/package.json` — adds `framer-motion` and `lucide-react`

## Apply
1. Back up the current frontend folder.
2. Copy the files in this patch into the matching paths in your repository, allowing `App.jsx` and `package.json` to be updated.
3. From the `frontend` directory run:
   ```bash
   npm install
   npm run build
   npm test
   ```
4. Verify the home-page section links, `/gallery`, `/map`, and Register modal locally.
5. Deploy the frontend after the build succeeds.

The old navbar markup remains in `legacyMarkup.html` but is hidden by a scoped CSS rule. This avoids disrupting the legacy page scripts and the registration modal. The existing section IDs and route paths are reused.

## Notes
- No `next/link` is used; standard anchors preserve this Vite app's current hash and route behavior.
- No TypeScript conversion or shadcn setup is required.
- The LinkedIn social link is a suggested company-page destination; verify it matches the official GEOSPATIAlS/Remosens page before publishing.
