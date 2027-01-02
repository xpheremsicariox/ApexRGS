# ApexRGS 1.19.2 Android notices and verification

This supplement accompanies the [release source revision](https://github.com/xpheremsicariox/ApexRGS/commit/4a91157c1f40c6c207033a1486880bbd57b69da7) and the signed APK with SHA-256 `5e1298040d6e8a8120c45e22d7d4aab35a2a11fb1974858e9f0b2cbac329113c`. Retain these credits with the app. The original sources and notices, core source references and app are separate downloads.

- [Data credits](DATA-NOTICES.md) identify the matching game metadata, transformations and index sources. The data comparison reproduced all 104,073 rows in order across 24 systems. The APK contains the complete CC BY-SA 4.0 text.
- [Compose Settings](runtime/Compose-Settings.txt) by Bernat Borrás Paronella covers the six Android modules. The license files from [2.0.0](https://github.com/alorma/Compose-Settings/blob/2.0.0/LICENSE) and [2.1.0](https://github.com/alorma/Compose-Settings/blob/2.1.0/LICENSE) share Git blob 30e2d29e9bb86656bb68c3154f6cbfb2fcc6850d. This supplement supplies the missing MIT notice. Include it in About on the next build.
- [Checker Framework](runtime/Checker-Framework.txt) includes the [upstream terms for 2.5.5](https://github.com/typetools/checker-framework/blob/checker-framework-2.5.5/LICENSE.txt), including the annotation license and classpath exception.
- The [release classpath report](https://github.com/xpheremsicariox/ApexRGS/actions/runs/53273616684) resolved 170 external artifacts at this app commit. The build uses code shrinking. A resolved dependency can be omitted from the final APK. All 106 version markers found in the signed APK matched the release report. This is an independent resolution of the pinned project, not a historical record of every byte in the original Gradle cache.
- runtime/libraries.csv lists archive checksums and declared license metadata. Seven dependencies inherit Apache 2.0 terms from the parent POMs in runtime/parent-licenses.csv. All seven child POM hashes matched the recorded files. runtime/notices.csv maps 11 notice entries to nine distinct texts in runtime/texts. The XZ 0BSD notice is in the app's Archive-libraries.txt. Reactive Streams 1.0.0 declares CC0.
- [Distribution notes](CHANNELS.md) cover the noncommercial terms and remaining review. Core license matching checks the candidate license files and APK identity. It cannot establish the complete original build inputs.

## Verification

Use Python 3.12 on Linux. From the extracted directory, run the commands below. The local APK is read only.

```sh
sha256sum -c SHA256SUMS
python3 verify_assets.py /path/to/ApexRGS-1.19.2.apk
python3 compare_runtime.py /path/to/ApexRGS-1.19.2.apk
```

To repeat the source comparisons, install Python msgpack and curl. The following commands read public metadata and POMs. The first command reads the database from the extracted application source tree. The signed database has the same Git blob as the file in that tree.

```sh
python3 verify_database.py /path/to/ApexRGS/apex-metadata-libretro-db/src/main/assets/libretro-db.sqlite
python3 parents.py
sha256sum -c SHA256SUMS
```
