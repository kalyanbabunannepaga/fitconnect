#!/bin/bash
# Double-click to install the developer tools for FitConnect: Java 21, Gradle, Node and IntelliJ IDEA.
# Safe to run again: anything already installed is skipped.

find_brew() {
  for b in /opt/homebrew/bin/brew /usr/local/bin/brew; do
    [ -x "$b" ] && { echo "$b"; return; }
  done
}

brew=$(find_brew)
if [ -z "$brew" ]; then
  echo "Installing Homebrew (the standard Mac installer for developer tools) from brew.sh."
  echo "It will ask for your Mac password. Nothing shows while you type it."
  /bin/bash -c "$(curl -fsSL https://raw.githubusercontent.com/Homebrew/install/HEAD/install.sh)"
  brew=$(find_brew)
fi
[ -n "$brew" ] || { echo "Homebrew was not installed. Nothing else was changed."; exit 1; }
eval "$("$brew" shellenv)"

failed=""
for tool in openjdk@21 gradle@8 node@24; do
  brew list --formula "$tool" >/dev/null 2>&1 || brew install "$tool" || failed="$failed $tool"
done

if ! ls -d /Applications/IntelliJ* >/dev/null 2>&1; then
  brew install --cask intellij-idea || failed="$failed intellij-idea"
fi

# Make new Terminal windows find these tools.
marker="# FitConnect developer tools"
if ! grep -qF "$marker" "$HOME/.zprofile" 2>/dev/null; then
  cat >> "$HOME/.zprofile" <<PROFILE

$marker
eval "\$($brew shellenv)"
export JAVA_HOME="$(brew --prefix openjdk@21)/libexec/openjdk.jdk/Contents/Home"
export PATH="\$JAVA_HOME/bin:$(brew --prefix gradle@8)/bin:$(brew --prefix node@24)/bin:\$PATH"
PROFILE
fi

export JAVA_HOME="$(brew --prefix openjdk@21)/libexec/openjdk.jdk/Contents/Home"
export PATH="$JAVA_HOME/bin:$(brew --prefix gradle@8)/bin:$(brew --prefix node@24)/bin:$PATH"
echo
echo "Installed versions:"
java -version 2>&1 | head -1
gradle --version 2>/dev/null | grep '^Gradle'
echo "Node $(node --version)"

if [ -n "$failed" ]; then
  echo "These did not install:$failed. Scroll up for the reason."
  exit 1
fi
echo "Done. You can close this window."
