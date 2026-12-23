#!/usr/bin/env bash
# Installs Motewind for the current user. No root needed, except for the optional dnf line below.
set -e
here="$(cd "$(dirname "$0")" && pwd)"
share="$HOME/.local/share/motewind"
mkdir -p "$share" "$HOME/.local/bin" "$HOME/.local/share/applications"
rm -rf "$share/web"; cp -r "$here/web" "$share/web"
install -m 755 "$here/motewind-desktop" "$HOME/.local/bin/motewind"
cat > "$HOME/.local/share/applications/motewind.desktop" <<DESK
[Desktop Entry]
Type=Application
Name=Motewind
Comment=Living dust, as a window or full screen
Exec=$HOME/.local/bin/motewind
Terminal=false
Categories=Graphics;
DESK
cat > "$HOME/.local/share/applications/motewind-settings.desktop" <<DESK
[Desktop Entry]
Type=Application
Name=Motewind Settings
Comment=Choose the Motewind wallpaper style, mural, colours and motion
Exec=$HOME/.local/bin/motewind --settings
Terminal=false
Categories=Graphics;
DESK
ext="$here/extension/motewind-wallpaper@fredrickmakoffu.github.io"
if [ -d "$ext" ]; then
  extdir="$HOME/.local/share/gnome-shell/extensions"
  mkdir -p "$extdir"
  rm -rf "$extdir/motewind-wallpaper@fredrickmakoffu.github.io"
  cp -r "$ext" "$extdir/motewind-wallpaper@fredrickmakoffu.github.io"
fi
if ! python3 -c "import gi; gi.require_version('WebKit','6.0')" 2>/dev/null; then
  echo "The window needs WebKitGTK 6. Install it with:"
  echo "  sudo dnf install webkitgtk6.0 python3-gobject gtk4"
  echo "(Until then 'motewind --browser' opens it in your browser instead.)"
fi
echo "Installed. Run: motewind   (or motewind --fullscreen)"
echo "Change the live wallpaper from Motewind Settings or: motewind --settings"
if command -v gnome-extensions >/dev/null 2>&1; then
  echo "To use it as a live GNOME wallpaper, enable the extension and log out and back in:"
  echo "  gnome-extensions enable motewind-wallpaper@fredrickmakoffu.github.io"
fi
