# Feature 5.0 originality and provenance register

Scope: Android repository, baseline feature4.0 commit `1d322aea571699e8672937b7d239e818bdcbc422`. This is a technical originality review, not legal clearance or a full comparison with a competitor's private database.

| Asset / component | Evidence in baseline | Feature 5.0 disposition |
| --- | --- | --- |
| Word and clue bank | 10,001 distinct answers; clue comments identify additional clues adapted from Princeton WordNet 3.0. Bundled `wordnet-license.txt`. Earlier seed compatibility maps in source. | Retain word order, flags and seed compatibility; independently reword 27 previously flagged clue entries through presentation overrides. Preserve bundled licence. Provenance of all non-WordNet entries not individually established. |
| Crossword boards | Seeded generator (`createRng`, `tryGenerate`, `generatePuzzle`) and local save regeneration in index.html. | Keep generator and historical seed versions; no imported competitor boards identified in the tree. |
| Nine picture subjects | Previously flagged subjects; most drawn using platform emoji; toaster used an undocumented WebP. | Nine self-generated colorful clue illustrations, covering twelve answer entries. No competitor asset was used as reference. |
| Legacy clue WebP files | 133 files, 168 bank rows; no image-specific source or licence record in baseline. | Legacy files remain removed from the source tree. All 168 affected answers now have newly created original picture clues (133 artwork designs, including the previously self-generated toaster). Original picture-presence metadata is retained for seeded layout compatibility. No legacy WebP is loaded or reused. |
| Other picture symbols | Platform-rendered Unicode emoji/symbols (no emoji font bundled in tree); selected inline Material Design Icons with embedded licence notice. | Preserve symbols and notice. Individual third-party icon provenance is not independently verified; confirm upstream paths/licences before release. |
| Mascot, choreographies and audio | Source includes SVG jester rig and keyframed choreography documented as original; sound and beat generation via Web Audio, no packaged audio files. | Preserve existing mascot and sounds; keep implementation history. Authorship claims are code-comment evidence only. Score token styling updated. |
| Launcher and brand images | Existing Android launcher assets, app-icon.png and icon-generation script; previous project design conversation indicates user/assistant-created branding. No per-asset manifest. | Retain user branding; confirm creation records and rights before release. |
| Native dependencies | Gradle specifies Google Firebase/Billing/Ads/UMP, AndroidX, Material and JUnit dependencies. | No changes to dependencies. Full resolved transitive licence inventory requires Gradle resolution and remains outstanding. |
| Store listing, videos and website | Not in this Android source tree. | Not changed or cleared; separately review owned marketing assets, store text, screenshots and website. |

## Self-generated artwork register

The app now contains 141 independently created vector designs covering 179 answers (132 new designs for 167 restored answers, plus the nine earlier designs). All 1,001 baseline picture-clue answers are retained. Each original drawing is marked **self-generated** in [docs/self-generated-clue-art.json](docs/self-generated-clue-art.json), with its answer mapping and SVG-fragment SHA-256. The [visual contact sheet](docs/self-generated-clue-art-preview.png) displays all 141 designs. The drawing source for the 132 new illustrations is [tools/generate-self-generated-clue-art.py](tools/generate-self-generated-clue-art.py); the complete artwork is embedded in index.html. No external reference images, icon paths or fonts were used for these original drawings. This does not certify third-party symbols elsewhere in the app.

## Visual differentiation
Field-note visual system: forest green, parchment, terracotta accents, square grid cells, under-board score cards with solved progress, distinct tray/tile geometry, Check action, typography and home styling. Preserved rules, turn sizes, difficulty settings, billing, ads, analytics, app ID, and version code. No workflow dispatch or release.

## Verification
See `tools/feature5-regression.cjs` for reproducible seeded layout, score, hint, recall, daily-seed and saved-state checks against baseline. Run from the repository root with Node.js. Android WebView visual/touch and live service testing still required before release.
