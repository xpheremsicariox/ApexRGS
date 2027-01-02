# Distribution review for ApexRGS 1.19.2

The intended channel is a free Android APK on GitHub. Keep the download and source files public together if the remaining review clears. A public release is separate from app signing.

| Component | Evidence from the signed APK | Distribution considerations |
| --- | --- | --- |
| Snes9x | The reference license is included. All four binaries report no JMA support. | Retain copyright, terms and component notices. Avoid sales, paid bundles and commercial promotions. |
| Genesis Plus GX | The reference license and component notices are included. | No sales or commercial activity. Modified distributions require the complete component sources subject to the license's system exception. |
| FinalBurn Neo | The full reference license matches its Git blob, including the original encoding. The bundled library hashes match LemuroidCores. | No profit or solicitation of donations for this project. Publish changes and comply with the cited MAME terms. A free post with paid benefits or a project funding request can still conflict. |
| MAME 2003-Plus | The APK includes the MAME 0.78 terms. The app identifies itself as ApexRGS. | Keep distribution noncommercial. Provide applicable source. Check derivative naming and prohibited modifications, including removal of startup notices. Avoid promoting unauthorized ROMs. |

The restrictions above are drawn from the pinned upstream texts in verified-licenses.csv. The GPL frontend also requires corresponding source. A source comparison does not decide the licensing compatibility of a combined work. Do not present the four terms as restrictions on the standalone GPL frontend.

## Remaining decisions

Keep the GitHub release in draft while historical build inputs and license compatibility remain open. The separately supplied core source archive contains candidate projects. Seventeen core projects expose commit markers. DOSBox Pure and Beetle Cygne expose only version strings. An exact match to the tested binary collection establishes file identity, not the builder's complete inputs.

The PS2 index contains 609 identifiers for 590 distinct CRCs. Its two upstream projects supplied filenames. No blanket grant for the collections or downloaded patches was established. Check listing use and on-demand retrieval separately. ARMSX2 remains a separate download, credited in the app.

Avoid funding requests, paid early access or member-only APKs. No Patreon page was reviewed. If a post or page solicits support for ApexRGS, leave it out of the distribution plan while FBNeo is included.
