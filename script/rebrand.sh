#!/usr/bin/env bash
#
# Re-apply Zime's package rename after merging upstream Trime.
#
#   com.osfans.trime  ->  io.github.zhis.zime
#
# Idempotent (safe to run repeatedly). The dot-form pattern is escaped so that
# slash-form URLs such as github.com/osfans/trime are NOT touched.
#
# This is a helper for the mechanical parts. The maintainer still reviews the
# merge result, handles rename/native edge cases, and verifies the build.
#
# Not handled here (do manually / by maintainer):
#   - JNI native symbols  Java_com_osfans_trime_*  ->  Java_io_github_zhis_zime_*
#   - JNI slash descriptors in app/src/main/jni/librime_jni/jni-utils.h
#   - any conflict that git left at BOTH the old and new path
#
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"

OLD_PKG='com.osfans.trime'
NEW_PKG='io.github.zhis.zime'
OLD_REL='com/osfans/trime'
NEW_REL='io/github/zhis/zime'

# Recursively move files from an old upstream tree into an existing new tree.
merge_tree() {
  local old="$1" new="$2" item name
  for item in "$old"/*; do
    [ -e "$item" ] || continue
    name="$(basename "$item")"
    if [ -d "$item" ] && [ -d "$new/$name" ]; then
      merge_tree "$item" "$new/$name"
    elif [ -e "$new/$name" ]; then
      echo "CONFLICT: $new/$name exists (upstream modify + rename); resolve manually"
    else
      git mv "$item" "$new/$name"
      echo "moved : $item -> $new/$name"
    fi
  done
}

# Move a com/osfans/trime tree under a source root to io/github/zhis/zime.
move_tree() {
  local root="$1"
  local old="$root/$OLD_REL"
  local new="$root/$NEW_REL"
  [ -d "$old" ] || return 0
  mkdir -p "$root/${NEW_REL%/*}"
  if [ ! -e "$new" ]; then
    git mv "$old" "$new"
    echo "moved : $old -> $new"
    return 0
  fi
  # New tree already exists (Zime's): move upstream leftovers in, report clashes.
  merge_tree "$old" "$new"
  find "$old" -depth -type d -empty -delete 2>/dev/null || true
}

for root in app/src/main/java app/src/test/java codegen/src/main/java; do
  move_tree "$root"
done

# Room schema directory (package-qualified name).
if [ -d "app/schemas/$OLD_PKG.data.clip.ClipDatabase" ]; then
  git mv "app/schemas/$OLD_PKG.data.clip.ClipDatabase" \
         "app/schemas/$NEW_PKG.data.clip.ClipDatabase"
  echo "moved : Room schema dir"
fi

# Rewrite package references in source / config / theme files.
# Only these file types are touched, so docs (.md) and scripts (.sh) that
# intentionally mention the old name are left alone.
SRC_GLOBS=( '*.kt' '*.java' '*.xml' '*.gradle' '*.kts' '*.pro' '*.properties' '*.yaml' '*.yml' '*.json' )
if git grep -q 'com\.osfans\.trime' -- "${SRC_GLOBS[@]}"; then
  git grep -zl 'com\.osfans\.trime' -- "${SRC_GLOBS[@]}" \
    | xargs -0 -r sed -i 's/com\.osfans\.trime/io.github.zhis.zime/g'
  echo "rewrote: package references in source/config/theme files"
fi

echo "--- leftover old references in source/config/theme (should be none) ---"
git grep -n 'com\.osfans\.trime' -- "${SRC_GLOBS[@]}" || echo "  (none)"