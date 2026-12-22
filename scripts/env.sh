# Points Gradle at tools kept in one folder outside the project. Used by the other scripts:  . scripts/env.sh
# Every value can be overridden, so CI and other computers can use their own.
export GRADLE_USER_HOME="${GRADLE_USER_HOME:-$HOME/.local/tidytasks-build}"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
if [ -z "${JAVA_HOME:-}" ] && [ -d "$HOME/.local/jdk-21/Contents/Home" ]; then
  export JAVA_HOME="$HOME/.local/jdk-21/Contents/Home"
fi
