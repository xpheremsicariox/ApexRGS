#!/usr/bin/env bash
# Attach only fixed, locally checked bytes to this unpublished release.
set -euo pipefail
cd "$1"
draft='repos/xpheremsicariox/ApexRGS/releases/507381690'
target=4a91157c1f40c6c207033a1486880bbd57b69da7
verify_draft() {
  gh api "$draft" | jq -e --arg sha "$target" '.draft and .id==507381690 and .target_commitish==$sha and (.tag_name=="v1.19.2" or .tag_name=="untagged-0e34cfab0424deaca091")' >/dev/null
}
sha256sum -c SHA256SUMS.txt
for name in ApexRGS-1.19.2.apk ApexRGS-1.19.2-sources-and-notices.zip ApexRGS-1.19.2-core-source-candidates.zip SHA256SUMS.txt; do
  verify_draft
  expected=$(sha256sum "$name" | cut -d' ' -f1)
  content=application/zip
  case "$name" in
    *.apk) content=application/vnd.android.package-archive ;;
    *.txt) content=text/plain ;;
  esac
  if ! gh api "$draft/assets" | jq -e --arg n "$name" 'any(.[]; .name==$n)' >/dev/null; then
    curl -fsS -H "Authorization: Bearer $GH_TOKEN" -H "Content-Type: $content" --request POST --upload-file "$name" \
      "https://uploads.github.com/$draft/assets?name=$name" | jq -e --arg h "sha256:$expected" '.state=="uploaded" and .digest==$h'
  fi
  id=$(gh api "$draft/assets" | jq -er --arg n "$name" --arg h "sha256:$expected" '.[] | select(.name==$n and .digest==$h and .state=="uploaded") | .id')
  gh api -H 'Accept: application/octet-stream' "repos/xpheremsicariox/ApexRGS/releases/assets/$id" | cmp - "$name"
  echo "Verified $name"
done
verify_draft
