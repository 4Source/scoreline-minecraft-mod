package io.github.foursource.scoreline.client;

/**
 * How the header of a per-item, per-block or per-mob column names its stat. Plain Java.
 */
public enum ColumnHeaderStyle {
    /** The object's icon, then its name and the stat type ("Diamond Ore: Times Mined"). */
    ICON_NAME_AND_TYPE,
    /** The object's name and the stat type, without the icon. */
    NAME_AND_TYPE,
    /** The object's icon and the stat type, the narrowest header. */
    ICON_AND_TYPE
}
