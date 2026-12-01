#!/usr/bin/env bash
set -euo pipefail
work="$(mktemp -d)"
trap 'rm -rf -- "$work"' EXIT
architecture="${1:-arm64-v8a}"
case "$architecture" in arm64-v8a|universal) ;; *) echo "ABI inválida: $architecture" >&2; exit 2;; esac
keybase=https://raw.githubusercontent.com/termux/termux-packages/master/packages/termux-keyring
mkdir -m 700 "$work/gnupg"
get_key() {
  local file="$1" fpr="$2"
  curl -fsSL --proto '=https' --proto-redir '=https' --retry 2 --max-time 60 "$keybase/$file" -o "$work/$file"
  gpg --batch --homedir "$work/gnupg" --import "$work/$file"
  gpg --batch --homedir "$work/gnupg" --export "$fpr" > "$work/$fpr.gpg"
  test -s "$work/$fpr.gpg"
  cat "$work/$fpr.gpg" >> "$work/termux.gpg"
}
get_key grimler.gpg 2C7F29AE97891F6419A9E2CDB0076E490B71616B
get_key termux-autobuilds.gpg CC72CF8BA7DBFA0182877D045A897D96E57CF20C

download() {
  local abi="$1" arch="$2" dir="$work/$1" deb
  mkdir -p "$dir"/{lists,archives}
  touch "$dir/status"
  printf 'deb [arch=%s signed-by=%s] https://packages.termux.dev/apt/termux-main stable main\n' "$arch" "$work/termux.gpg" > "$dir/sources.list"
  local -a aptopts=(
    -o "APT::Architecture=$arch" -o "APT::Architectures::=$arch"
    -o "Dir::Etc::sourcelist=$dir/sources.list" -o Dir::Etc::sourceparts=-
    -o "Dir::State::status=$dir/status" -o "Dir::State::lists=$dir/lists"
    -o "Dir::Cache::archives=$dir/archives" -o Dir::Cache::pkgcache= -o Dir::Cache::srcpkgcache=
    -o "APT::Sandbox::User=$(id -un)" -o Acquire::Retries=2
    -o Acquire::AllowInsecureRepositories=false -o APT::Get::AllowUnauthenticated=false
  )
  apt-get "${aptopts[@]}" -o APT::Update::Error-Mode=any update
  apt-get "${aptopts[@]}" -y --download-only --no-install-recommends install nodejs-lts ffmpeg libcurl ca-certificates
  mkdir -p "$dir/root"
  local notices="$PWD/app/src/main/assets/termux-notices/$abi"
  mkdir -p "$notices"
  for deb in "$dir/archives/"*.deb; do
    dpkg-deb -x "$deb" "$dir/root"
    dpkg-deb -W --showformat='${Package} ${Version} ${Architecture}\n' "$deb"
  done > "$notices/packages.txt"
  local prefix="$dir/root/data/data/com.termux/files/usr"
  if [[ -d "$prefix/share/doc" ]]; then
    (cd "$prefix/share/doc" && find . -type f \( -iname 'copyright*' -o -iname 'license*' -o -iname 'copying*' \) -exec cp --parents -t "$notices" {} +)
  fi
  python3 scripts/package-termux-elf.py "$prefix" "app/src/main/jniLibs/$abi" "$abi"
}
# Mozilla trust store distributed by curl; check the published SHA-256.
ca_url=https://curl.se/ca/cacert.pem
curl -fsSL --proto '=https' --proto-redir '=https' --retry 2 --max-time 60 "$ca_url" -o "$work/cacert.pem"
curl -fsSL --proto '=https' --proto-redir '=https' --retry 2 --max-time 60 "$ca_url.sha256" -o "$work/cacert.sha256"
ca_sha="$(awk 'NR == 1 {print $1; exit}' "$work/cacert.sha256")"
[[ "$ca_sha" =~ ^[a-fA-F0-9]{64}$ ]]
printf '%s  %s\n' "$ca_sha" "$work/cacert.pem" | sha256sum -c -
grep -q '^-----BEGIN CERTIFICATE-----' "$work/cacert.pem"
mkdir -p app/src/main/assets/termux-runtime
install -m 644 "$work/cacert.pem" app/src/main/assets/termux-runtime/cacert.pem

download arm64-v8a aarch64
if [[ "$architecture" == universal ]]; then download armeabi-v7a arm; fi
