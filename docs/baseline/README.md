# Homepage baseline

Captured at effd296 through the production Next server, Spring JAR and PostgreSQL seed. Empty cart, disabled live services, closed guide and collapsed departments. The page body matched index.html. Full-page images use the viewport dimensions in their filenames.

[Desktop, 1440 × 900](home-1440x900.png) · [Mobile, 390 × 844](home-390x844.png)

The cream header carries the existing logo, spaced wordmark, navigation and navy cart with a gold count. The dark gradient overlays the whiskey glass and decanter in hero.webp. The left-aligned serif headline reads “The good stuff is up North.” with italic gold emphasis. Preserve the catalog and visit buttons, store information bar, six illustrated department tiles, wine-colored occasion panel, hours and contact section, in-store warnings, navy footer and floating Ask Peavine control. Mobile uses a compact cart, two-column department tiles and stacked content.

Keep Georgia and Times New Roman display fallbacks, system sans body, ink #102733, navy #081f2d, paper #f9f7f1, wine #732d40 and gold #f4be6e. Browser font substitution can affect pixel comparisons.

## Recheck

Use a running local stack with integrations disabled. The test stays on loopback and never submits a form. Use Python 3.12 in an isolated environment with system Chromium 156.0.8078.79 on Debian 13 and matching fonts. If chromium is absent from PATH, Playwright uses its installed browser and results may differ.

```sh
python -m pip install playwright==1.62.0 Pillow==13.0.0
python docs/baseline/check.py --port 3000
```

Phase 0 used port 3300. Both screenshots and the cart flow passed twice. A preliminary click during navigation missed the cart update. The check waits for scripts to load before interacting. Verify early clicks under slow loading separately. Tests use reduced motion, en-US and device scale 1. Each size checks horizontal overflow, department count, cart badge, search, product navigation, add, quantity, reload and removal.

Any size change or more than 25 differing pixels fails and writes actual screenshots to the working directory. A repeated capture varied by 19 pixels around the mobile cart edges. Check browser and font versions before diagnosing layout drift. Use --record only after explicit approval and inspect both images before committing. Do not overwrite baselines just to pass a check.
