---
supersedes: []
---
# The version line opens About, from one shared label
What: `VersionLabel(onOpenAbout, modifier, prefix, style)` in `app.softfog.core.about` shows `AppVersion.hud` on one line, never cut, and opens About when tapped. Apps use it wherever they show their version in the main UI, and keep About in their menu, since nothing shows that the version can be tapped. core 0.12.0. Public API, additive: amvc replaces the text in its two top bars; tbdm replaces the body of its own `VersionLabel` (its D-130) and can keep that function as a wrapper. apd is unaffected.
Why: The user asked whether amvc should follow tbdm, where the version opens About (2026-12-31), and approved sharing the label ("lgtm", 2026-12-31): two copies could drift apart.
