# Bastet performance engineering report

## A. Starting state

- **Repository:** `yahyasleem404/bastet`
- **Branch:** `feature/tracks-tab`
- **Starting HEAD:** `1500695b60328b76246f68371ecf23695db036a1`
- **Starting working tree:** clean
- **Ancestry:** `main` merge base `3daf8b7bb429bc91cda04e06efabbfd1c8ed975b`; branch was 98 commits ahead with 98 commits on the feature side and none on `main`.
- **PR:** #4, open draft, head `feature/tracks-tab`, base `main`, no unresolved review comments or reviews.
- **Starting CI:** the latest workflow run for the starting commit was successful.

## B. Investigation findings

| Subsystem | Source | Root cause or finding | Evidence | Severity | Status |
|---|---|---|---|---|---|
| Artwork cache | `ArtLoader.kt` | Concurrent misses for the same URI and size could decode the same artwork more than once. | Cache lookup and thumbnail load were not request-coalesced. | Medium | Fixed |
| Artwork transitions | `Common.kt` | Every cover that changed from placeholder to bitmap used a Compose crossfade, adding rendering work during repeated list updates. | `Crossfade` surrounded every cover render. | Low/Medium | Fixed |
| Library list flattening | `Ui.kt` | The tracks destination rebuilt `library.flatMap { it.tracks }` during app-shell recomposition. | Direct flattening occurred in the composable call site instead of a remembered derived list. | Low/Medium | Fixed |
| Artist-band tracks | `Library.kt` | Each artist band's `tracks` getter repeated `albums.flatMap { it.tracks }`. | Getter allocated a new flattened list on each access. | Low | Fixed |
| Playback snapshots | `Player.kt`, `Ui.kt` | The app shell, mini player, and now-playing screen could maintain separate player listeners and read snapshots independently. | Three independent listener paths existed. | Medium | Fixed |
| Playback persistence | `PlaybackService.kt` | `onEvents` serialized the complete queue for all player events, potentially including frequent position updates. | Full queue JSON persistence was called without filtering event type. | Medium | Fixed |
| Library grouping | `MainActivity.kt`, `Library.kt` | Library grouping already runs on `Dispatchers.Default`, and the MediaStore load runs on `Dispatchers.IO`. | Existing branch implementation and source inspection. | — | Already efficient |
| Lazy list identities | `Tracks.kt`, `Screens.kt`, `Queue.kt`, `PodcastsUi.kt`, `Home.kt` | Major lists use stable keys based on track IDs, album keys, names, GUIDs, feeds, or media IDs. Queue keys include the item identity and position because the queue is reorderable. | Static source inspection. | — | Already efficient |
| Artwork dimensions | `Common.kt`, `Tracks.kt`, `Screens.kt`, `Player.kt`, `Home.kt` | Small thumbnails already use 144-160 px requests; album grids use 320 px by default; now playing uses 720 px. | Existing branch implementation. | — | Already efficient |
| Background library refresh | `MainActivity.kt` | MediaStore changes are debounced for 750 ms and refresh the library on an increment. | Existing `ContentObserver` implementation. | — | Already efficient |
| Collection recomposition | `Collection.kt`, list screens | The collection store exposes one immutable `CollectionData` state object, so a collection update can invalidate any composable reading it. | Static architecture inspection. This broad invalidation was not measured in Compose or isolated as the dominant scroll defect. | Unknown | Not confirmed |
| Main-thread collection sorting | `Tracks.kt`, `Screens.kt`, `Home.kt` | Sorting/filtering is generally memoized by input state; however, large collections have not been physically profiled. | `remember` boundaries are present. | Unknown | Not confirmed |
| Frame-level scrolling | Android UI | No emulator, Android Studio profiler, or ADB device was available in this environment. | Local environment lacked ADB, an SDK/emulator, and a connected device. | Unknown | Not measurable here |

## C. Implementation

### Artwork request coalescing

- **Files:** `ArtLoader.kt`
- **Change:** Added a per-URI/size in-flight latch to the existing process-wide LRU cache.
- **Reason:** Prevents duplicate concurrent thumbnail decoding for the same request and keeps unrelated artwork requests independent.
- **Expected impact:** Fewer duplicate bitmap allocations and repeated thumbnail loads during rapid or repeated cover composition.
- **Trade-off:** Waiters block on the one matching decode only; failed loads retry rather than sharing stale results.

### Direct cover rendering

- **Files:** `Common.kt`
- **Change:** Removed the crossfade wrapper from `Cover`.
- **Reason:** Eliminate crossfade invalidation and composition work for static covers.
- **Expected impact:** Lighter lazy-list item updates with unchanged placeholder and bitmap visuals.
- **Trade-off:** Artwork appearance is immediate instead of animated.

### Precomputed library track lists

- **Files:** `Library.kt`, `Ui.kt`
- **Change:** Cached flattened artist tracks in `Band` and memoized the app-shell all-tracks list.
- **Reason:** Avoid repeated full-library flattening when rebuilding shell or tracks composables.
- **Expected impact:** Lower allocation and recomposition work for the Tracks destination.
- **Trade-off:** Adds one derived `List<Track>` reference per artist and one app-level reference.

### Shared playback snapshot

- **Files:** `Player.kt`, `Ui.kt`
- **Change:** Passed the app-shell `Now` snapshot to the mini player and now-playing screen instead of attaching separate listeners.
- **Reason:** Eliminates duplicate `Player.Listener` reads and independent state propagation.
- **Expected impact:** Fewer playback-related recompositions and listener callbacks.
- **Trade-off:** The app shell remains the ownership boundary for the shared snapshot.

### Filtered playback persistence

- **Files:** `PlaybackService.kt`
- **Change:** Restricted full queue persistence in `onEvents` to timeline, media-transition, playback-state, play-ready, and position-discontinuity events.
- **Reason:** Avoid queue-wide JSON serialization for ordinary position/progress events.
- **Expected impact:** Less main-service thread serialization and disk-write activity during playback.
- **Trade-off:** The existing 5-second periodic saver and synchronous `onDestroy` save preserve recovery; rapid state changes outside those events rely on the periodic save.

## D. Performance verification

- **Baseline measurement:** Static source analysis and CI baseline only. No numeric frame, jank, CPU, memory, or allocation baseline was available.
- **Final measurement:** Same limitation; no Android Studio, ADB, emulator, or physical device was available.
- **Build environment:** GitHub-hosted Ubuntu runner with Java 17, Gradle 8.9 workflow.
- **Frame timing:** Not measured.
- **Jank percentage:** Not measured.
- **Memory observations:** Not measured. The artwork LRU remains bounded by 1/8 of JVM max memory and uses bitmap allocation bytes for eviction.
- **Cache behavior:** Request coalescing is implemented for identical URI/size requests; cache eviction remains owned by the existing `LruCache`.
- **Known limitations:** Real-device scrolling, frame cadence, rapid-navigation behavior, and memory-growth behavior remain unverified here.

## E. Regression verification

- `git diff --check`: passed.
- Android debug APK workflow: passed for implementation commit `81e60978563c74c06406795a224fa4edf624e1c0`.
- APK integrity: downloaded artifact passed ZIP integrity checking.
- Unit-test module: none exists in the repository.
- Instrumentation-test module: none exists.
- Lint task: no separate lint task is configured in the repository workflow.
- Release build: not configured as part of the PR workflow.
- Physical-device behavior: unverified.

Manual regression checklist:

1. Play, pause, seek, previous, next, shuffle, repeat, and background playback.
2. Stop playback: verify queue clearing, now-playing close, mini-player removal, current library screen retention, and no stopped queue restore after restart.
3. Headset controls and notification controls.
4. Music queue add/play-next/remove/clear/reorder behavior.
5. Podcast subscriptions, episodes, downloads, chapter navigation, and playback restoration.
6. Tracks sorting/search, album and artist navigation, favorites, and playlist editing.
7. Artist chronology and unknown release-year handling.
8. Theme switching, custom palette, HEX editing, cover tint, and Silver's Forest persistence.

## F. Git and CI

- **Performance implementation commit:** `81e60978563c74c06406795a224fa4edf624e1c0`
- **Phase commit message:** `Reduce scrolling and artwork overhead`
- **Verification run:** https://github.com/yahyasleem404/bastet/actions/runs/51586978498
- **Verification result:** success
- **APK artifact:** `bastet-golden-edition-debug`, ID `17769285373`, 13,076,481 bytes, unexpired
- **Artifact commit:** workflow head SHA `81e60978563c74c06406795a224fa4edf624e1c0`
- **PR:** #4 remains open and unmerged.

## G. Final verdict

**PARTIALLY COMPLETE** — the final APK build for the performance implementation passed and the exact commit artifact was verified, but real-device frame timing, scrolling, memory profiling, and instrumentation/regression behavior could not be measured or executed in this environment.
