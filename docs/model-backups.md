# Repeated feedback and model-inclusive backups

## Multiple questionnaires

The Home feedback dialog can be reopened throughout the day. Every submission has a Unix-millisecond timestamp, rather than a day key. The UI displays the count saved on the current local day. A transaction in DataStore assigns the next available millisecond on the rare occasion of a timestamp collision. No 256-record truncation is applied any longer. Duplicate records on merge are recognized by timestamp and content; different records sharing a timestamp are retained at adjacent available timestamps. An old two-field observation at the same timestamp and with the same effect rating is treated as the legacy representation of a richer record. Existing exact timestamp duplicates already dropped by earlier releases cannot be recovered. The model still requires distinct dates for its predictive validation gates; multiple answers on one day do not bypass those requirements. The sleep model retains its one-night/overlap filter.

## JSON versions and menu

Settings → My Data offers four actions: export/import legacy JSON (v1), and export/import data and trained model (v2). Files have separate names and each import action checks its version. The legacy format is unchanged and remains the format for cloud backups. The model format contains the same ordinary data and a `trainedModel` object; it is not intended for import into an older APK. A legacy backup from this release can contain more than 256 observations, but an older APK may truncate them on import/re-export.

## Automatic daily backups

Turn on **Settings → My Data → Daily local backups** to save a model-inclusive v2 JSON file in **Downloads/CaffeineHealth Backups**. The switch is off by default and stays specific to the device. WorkManager schedules a background run when enabled and periodically thereafter, about once every 24 hours. Android may defer work. An existing automatic backup for the current app-local date prevents duplicate saves.

After a complete backup is visible, the app retains the seven most recently created automatic files it owns in that folder. A failed write leaves previous copies in place. Files written by other apps and manual exports are excluded from rotation. Turning the switch off cancels future runs and keeps existing files. If a storage or size error prevents completion, My Data shows the last error. [Android periodic work](https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work) · [Shared storage and pending files](https://developer.android.com/training/data-storage/shared/media)

`trainedModel` includes an algorithm identifier (`pk-reservoir-v1`), cutoff timestamp, resolved zone, selected half-life in minutes, body weight, habitual intake seed, observation count, and the actual trained state of both recurrent models. Each recurrent state includes its eight hidden activations, nine learned readout weights (intercept included), prior observation context, training count, accumulated prediction and baseline losses, distinct evaluation dates, learning gate, and time-dependent correction state. The sleep state also contains its night observations and calibration state. The fixed reservoir is generated deterministically by the versioned algorithm and is not stored as arbitrary executable code.

## Restore semantics

The current application trains deterministically by replaying the consumption and feedback history. The v2 importer uses the archived zone and cutoff to reconstruct the model and compare every checkpoint field, allowing a small floating-point tolerance. Missing, unsupported or mismatched checkpoints are rejected before database replacement. The backup is not a trusted external model file: arbitrary imported weights are never executed. Replaying a replacement backup restores the same model with matching data, algorithm, settings and zone. Subsequent predictions are reconstructed from the restored history, so a separate persistent weights database is not required. A merge combines observations and learns from the resulting history rather than overwriting local weights with a checkpoint trained on a different dataset. Same-timestamp/same-name consumption multiplicity is preserved up to the maximum count in either history; matching local entries are retained. The Room operations are transactional. DataStore settings are written separately after the database transaction; there is no cross-storage atomic commit.

If system-zone mode is enabled, travel or a different device zone can change subsequent chronological model predictions even though the saved checkpoint has been validated in its original zone. New observations, edited consumption or profile data and algorithm upgrades can change the model. The importer currently supports algorithm version `pk-reservoir-v1` only. It does not import an arbitrary externally trained network or guarantee compatibility with future incompatible model implementations.

## Portable custom drink images

A v2 backup includes available custom drink images used by presets or consumption history. The optional `customDrinkImages` object maps a referenced image name to Base64-encoded bytes, with one payload per referenced file path. Export reads only supported images owned by the app in its custom drink image directory. A missing image cannot be recovered from its reference alone.

Import checks embedded image data before database replacement, creates local copies in the receiving app's private image directory, and rewrites imported image references. A merge preserves matching local rows and only creates images for newly inserted records. Existing v1 and image-free v2 backups still import. Legacy v1 files continue to carry references alone.

## Privacy and size

The JSON is plaintext and can contain personal consumption, health-related feedback, genetic/profile settings, learned state and images. Keep it private. The existing 10 MiB input limit includes the encoded images; v2 export rejects files that exceed it. Long histories may require significant CPU/memory to replay. Removing the feedback retention limit prevents silent loss but does not restore observations discarded in prior releases. No schema migration or external ML dependency is required.
