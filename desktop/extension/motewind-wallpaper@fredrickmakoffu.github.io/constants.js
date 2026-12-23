// Identifiers shared by the extension and the Motewind desktop launcher.
export const APP_ID = 'org.motewind.Wallpaper';
export const WINDOW_TITLE = 'Motewind Wallpaper';

// D-Bus control interface exported by `motewind --wallpaper`.
// The GTK application owns the APP_ID bus name and exports this object on it.
export const CONTROL_BUS_NAME = APP_ID;
export const CONTROL_OBJECT_PATH = '/org/motewind/Wallpaper/Control';
export const CONTROL_INTERFACE = 'org.motewind.Wallpaper.Control';
