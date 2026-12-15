#!/usr/bin/env bash
# تجهيز أندرويد SDK جوه الكودسبيس. نفس الخطوات اللي في الـCI.
set -e

SDK="${ANDROID_HOME:-/usr/local/android-sdk}"
sudo mkdir -p "$SDK/cmdline-tools"
sudo chown -R "$(id -u):$(id -g)" "$SDK"

if [ ! -x "$SDK/cmdline-tools/latest/bin/sdkmanager" ]; then
  for b in 13114758 12700392 11076708; do
    if curl -fsSLo /tmp/clt.zip "https://dl.google.com/android/repository/commandlinetools-linux-${b}_latest.zip"; then
      echo "cmdline-tools build $b"
      break
    fi
  done
  unzip -q /tmp/clt.zip -d "$SDK/cmdline-tools"
  rm -rf "$SDK/cmdline-tools/latest"
  mv "$SDK/cmdline-tools/cmdline-tools" "$SDK/cmdline-tools/latest"
fi

export PATH="$SDK/cmdline-tools/latest/bin:$SDK/platform-tools:$PATH"
yes | sdkmanager --licenses > /dev/null || true
sdkmanager --install "platforms;android-36" "build-tools;36.0.0" "platform-tools"

grep -q 'ANDROID_HOME' "$HOME/.bashrc" 2>/dev/null || {
  echo "export ANDROID_HOME=$SDK" >> "$HOME/.bashrc"
  echo "export ANDROID_SDK_ROOT=$SDK" >> "$HOME/.bashrc"
  echo 'export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"' >> "$HOME/.bashrc"
}

echo "جاهز: $(sdkmanager --version)"
