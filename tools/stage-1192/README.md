# ApexRGS 1.19.2 emulator source references

The APK retains the libraries tested in master build 410. This archive contains the upstream projects identified during source review, including optional dependencies for other platforms. The historical Android build inputs are still under review. Exact correspondence with the APK has not been established. DOSBox Pure and Beetle Cygne expose version strings only.

## Finding a project

Use sources.csv to match each core and relative dependency location to a source archive, commit and SHA-256. The root project has a dot in the dependency path. Each tarball has a leading directory. In a clean environment, place its contents under the specified path, starting with the root and working down through dependencies. Repeated references share a single archive. The index includes optional dependencies which may be unused on Android. The gnulib and libpng mirrors use the commits specified by the original Git links.

The 19 root archives match 30,754 Git files, including symlink targets. trees.json lists files where the archive and Git differ only in line endings. The dependency archives were checked for revision labels and the available notice hashes. SHA256SUMS checks the files inside this package.

## Build records

The reference-builds folder contains the separate comparison build scripts and records from ApexRGS commit 9d255840f28a9ee1dc0d19b9ccf18fb94cc474ff. The comparison builds have different hashes. Their app code and binaries are excluded. See docs/SOURCE-BUILDS.md inside that folder for build instructions. The app, patched frontend, CHD reader, license index and signed APK checks are provided separately. Retain all applicable notices.
