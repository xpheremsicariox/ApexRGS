# ApexRGS 1.19.2 core build comparison

The [JNI run](https://github.com/xpheremsicariox/ApexRGS/actions/runs/53097101272) at `207bf0c` and the [CMake run](https://github.com/xpheremsicariox/ApexRGS/actions/runs/53097052634) at `88b7fbf` passed for all 69 targets. The [artifact digests](github-artifacts.json) identify the nine original GitHub report downloads. The [consolidated records](reports.json) preserve the parsed contents after artifact expiry.

[All 69 hashes](comparison.csv) differ from the prebuilt inventory at `8f3e818`. Changes in toolchains, flags and build metadata can affect the result. We cannot infer the origin of the old binaries from this comparison. The [eight locally checked ARM64 files](local-arm64.csv) matched the corresponding new GitHub builds byte for byte. ProSystem also matched after extracting and using the offline JNI archive.

These results cover compilation and static ELF checks only. The original binaries remain in the app. Check the [build guide](../SOURCE-BUILDS.md) for source retrieval, testing and distribution requirements.

Run from the root of this revision to reproduce the comparison from the saved reports.

```sh
python3 - <<'PY'
import json, pathlib, subprocess, tempfile
folder = pathlib.Path("docs/android-source-builds")
with tempfile.TemporaryDirectory() as tmp:
    for name, report in json.loads((folder / "reports.json").read_text()).items():
        path = (pathlib.Path(tmp) / name).resolve()
        if not path.is_relative_to(pathlib.Path(tmp).resolve()):
            raise ValueError(name)
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps(report))
    comparison = subprocess.check_output(["python3", "tools/verify-source-reports.py", tmp])
    if comparison != (folder / "comparison.csv").read_bytes():
        raise ValueError("Comparison changed")
    print("Verified all 69 build records")
PY
```
