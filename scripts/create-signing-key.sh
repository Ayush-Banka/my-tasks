#!/bin/sh
# Makes the key that signs the app, once. Android only installs an update over the app if it is signed with the
# same key, so keep a safe copy of the folder it prints. The key stays outside the project and is never committed.
set -eu
. "$(dirname "$0")/env.sh"
DIR="$HOME/Library/Application Support/Tidy Tasks"
[ -f "$DIR/signing.properties" ] && { echo "A signing key already exists in: $DIR"; exit 0; }
umask 077
mkdir -p "$DIR"
PASS=$(LC_ALL=C tr -dc 'A-Za-z0-9' < /dev/urandom | head -c 32 || true)
printf '%s' "$PASS" > "$DIR/pass.tmp"
"$JAVA_HOME/bin/keytool" -genkeypair -keystore "$DIR/signing.jks" -storetype PKCS12 -storepass:file "$DIR/pass.tmp" \
  -alias tidytasks -keyalg RSA -keysize 3072 -validity 12000 -dname "CN=Tidy Tasks" 2>/dev/null
rm "$DIR/pass.tmp"
printf 'storeFile=%s\nstorePassword=%s\nkeyAlias=tidytasks\n' "$DIR/signing.jks" "$PASS" > "$DIR/signing.properties"
echo "Signing key created in: $DIR"
