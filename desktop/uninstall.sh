#!/usr/bin/env bash
if command -v gnome-extensions >/dev/null 2>&1; then
  gnome-extensions disable motewind-wallpaper@fredrickmakoffu.github.io 2>/dev/null || true
fi
rm -rf "$HOME/.local/share/motewind" "$HOME/.local/bin/motewind" \
  "$HOME/.local/share/applications/motewind.desktop" \
  "$HOME/.local/share/applications/motewind-settings.desktop" \
  "$HOME/.local/share/gnome-shell/extensions/motewind-wallpaper@fredrickmakoffu.github.io"
echo "Removed."
