package io.github.foursource.scoreline.client.ui.statpicker;

/** The bar at the left end of a stat picker's row: which columns show the row's stat. */
public enum ColumnMark {
    /** No column; no bar. */
    NONE,
    /** Another column than the edited one; a grey bar. */
    OTHER,
    /** The edited column; a white bar. */
    EDITED
}
