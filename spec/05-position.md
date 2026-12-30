# Position in long lists

`app.softfog.core.position`: how a long list says where the reader is and lets them come back. The changelog screen uses it; apps may use it for their own lists.

- **Readout** `19/88 · 20%` (`PositionReadout`): the item at the top of the list, counted from 1, of all items. An item is what the reader would name (a release, a torrent, a log line), never a line of text: lines change with font size, rotation and what is expanded, so a line number doesn't lead back to the same place. The percentage comes from the same count, with the share of the top item already passed. At the end it reads `88/88 · 100%`.
- **When:** only on lists taller than `ListPosition.MIN_SCREENS` (3) screens (`LazyListState.isLong`). It is always visible there, not only while scrolling. Once shown it stays while the screen is open.
- **Gauge** (`PositionGauge`): a thin line of the same fraction, for display only: too thin to touch, and dragging sideways to move down is awkward.
- **Jump:** a tap on the readout opens a sheet with one box (`JumpTarget.parse`) that takes a name, the start of a name up to a dot, a number, or a percentage. It names the target before Go; a number out of range goes to the nearest end and says so. After a jump the sheet offers the way back.
- An item near the end can't come to the top of the screen. After a jump it is marked, and the readout names it until the reader scrolls.
