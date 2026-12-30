package io.github.luanfrombrazil.kvasir.ui;

import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;

import java.util.List;
import java.util.Map;

/**
 * The icons of the Telas v2 components, drawn on a 24 by 24 grid with a 2 px stroke, as in Figma.
 * Each one is a list of SVG paths.
 */
public final class Icons {

    public static final Color DEFAULT = Palette.TEXT_2;

    /** The colors, besides those of the text, that an icon can be drawn in and still follow the theme. */
    private static final List<String> THEMED = List.of("-sb-accent", "-sb-done", "-sb-blocked", "-sb-doing",
            "-sb-available", "-sb-play", "-sb-star", "-sb-star-off", "-sb-proposal", "-sb-author", "-sb-kind",
            "-sb-no-state", "-sb-lost-state", "-sb-late", "-sb-today", "-sb-link", "-sb-on-color");

    /** Icons of the bars (tabs, tool buttons), as in IntelliJ's New UI. */
    public static final double TOOLBAR = 16;
    /** The glyphs of minimize, maximize, restore and close, as in Windows 11. */
    public static final double WINDOW_GLYPH = 10;
    /** The stroke on screen, in pixels, whatever the icon's size: thin, as in IntelliJ. */
    public static final double STROKE = 1.25;
    /** The diameter of the dots (··· and the drag handle), larger than the line so they still show. */
    public static final double DOT = 2;

    private static final Map<String, List<String>> PATHS = Map.ofEntries(
            Map.entry("layers", List.of("M12 2L21 7L12 12L3 7L12 2Z", "M3 12L12 17L21 12", "M3 17L12 22L21 17")),
            Map.entry("graph", List.of(
                    "M6 15C7.65685 15 9 13.6569 9 12C9 10.3431 7.65685 9 6 9C4.34315 9 3 10.3431 3 12C3 13.6569 4.34315 15 6 15Z",
                    "M18 8C19.6569 8 21 6.65685 21 5C21 3.34315 19.6569 2 18 2C16.3431 2 15 3.34315 15 5C15 6.65685 16.3431 8 18 8Z",
                    "M18 22C19.6569 22 21 20.6569 21 19C21 17.3431 19.6569 16 18 16C16.3431 16 15 17.3431 15 19C15 20.6569 16.3431 22 18 22Z",
                    "M8.6 10.5L15.4 6.5M8.6 13.5L15.4 17.5")),
            Map.entry("kanban", List.of(
                    "M19 3H5C3.89543 3 3 3.89543 3 5V19C3 20.1046 3.89543 21 5 21H19C20.1046 21 21 20.1046 21 19V5C21 3.89543 20.1046 3 19 3Z",
                    "M8 7V14M12 7V11M16 7V16")),
            Map.entry("list", List.of("M8 6H21M8 12H21M8 18H21", "M3 6H3.01M3 12H3.01M3 18H3.01")),
            Map.entry("calendar", List.of(
                    "M19 4H5C3.89543 4 3 4.89543 3 6V20C3 21.1046 3.89543 22 5 22H19C20.1046 22 21 21.1046 21 20V6C21 4.89543 20.1046 4 19 4Z",
                    "M16 2V6M8 2V6M3 10H21")),
            Map.entry("filter", List.of("M22 3H2L10 12.46V19L14 21V12.46L22 3Z")),
            Map.entry("sort", List.of("M11 16L7 20L3 16M7 20V4M13 8L17 4L21 8M17 4V20")),
            Map.entry("plus", List.of("M12 5V19M5 12H19")),
            Map.entry("chevron-down", List.of("M6 9L12 15L18 9")),
            Map.entry("chevron-up", List.of("M18 15L12 9L6 15")),
            Map.entry("theater", List.of("M20 6H4C2.9 6 2 6.9 2 8V16C2 17.1 2.9 18 4 18H20C21.1 18 22 17.1 22 16V8C22 6.9 21.1 6 20 6Z")),
            Map.entry("fit-height", List.of("M4 3H20M4 21H20", "M12 7V17M9 10L12 7L15 10M9 14L12 17L15 14")),
            Map.entry("fit-width", List.of("M3 4V20M21 4V20", "M7 12H17M10 9L7 12L10 15M14 9L17 12L14 15")),
            Map.entry("rotate-left", List.of("M3 12A9 9 0 1 0 12 3A9.75 9.75 0 0 0 5.26 5.74L3 8", "M3 3V8H8")),
            Map.entry("chevron-right", List.of("M9 18L15 12L9 6")),
            Map.entry("chevron-left", List.of("M15 18L9 12L15 6")),
            Map.entry("close", List.of("M18 6L6 18M6 6L18 18")),
            Map.entry("deck", List.of("M8 7H19C20.1 7 21 7.9 21 9V19C21 20.1 20.1 21 19 21H8C6.9 21 6 20.1 6 19V9C6 7.9 6.9 7 8 7Z", "M3 16V5C3 3.9 3.9 3 5 3H16")),
            Map.entry("git-branch", List.of("M6 3V15", "M18 9A3 3 0 1 0 18 3A3 3 0 0 0 18 9Z", "M6 21A3 3 0 1 0 6 15A3 3 0 0 0 6 21Z", "M18 9A9 9 0 0 1 9 18")),
            Map.entry("external", List.of("M18 13V19C18 20.1 17.1 21 16 21H5C3.9 21 3 20.1 3 19V8C3 6.9 3.9 6 5 6H11", "M15 3H21V9", "M10 14L21 3")),
            Map.entry("search", List.of(
                    "M11 19C15.4183 19 19 15.4183 19 11C19 6.58172 15.4183 3 11 3C6.58172 3 3 6.58172 3 11C3 15.4183 6.58172 19 11 19Z",
                    "M21 21L16.7 16.7")),
            Map.entry("sliders", List.of("M4 21V14M4 10V3M12 21V12M12 8V3M20 21V16M20 12V3M1 14H7M9 8H15M17 16H23")),
            Map.entry("folder", List.of("M4 20H20C21.1 20 22 19.1 22 18V8C22 6.9 21.1 6 20 6H12.1C11.43 6 10.78 5.66 10.41 5.1L9.6 3.9C9.23 3.34 8.6 3 7.93 3H4C2.9 3 2 3.9 2 5V18C2 19.1 2.9 20 4 20Z")),
            Map.entry("file", List.of(
                    "M14.5 2H6C4.9 2 4 2.9 4 4V20C4 21.1 4.9 22 6 22H18C19.1 22 20 21.1 20 20V7.5L14.5 2Z",
                    "M14 2V8H20")),
            Map.entry("document", List.of(
                    "M14.5 2H6C4.9 2 4 2.9 4 4V20C4 21.1 4.9 22 6 22H18C19.1 22 20 21.1 20 20V7.5L14.5 2Z",
                    "M14 2V8H20M16 13H8M16 17H8M10 9H8")),
            Map.entry("book", List.of("M4 19.5V4.5C4 3.12 5.12 2 6.5 2H20V22H6.5C5.12 22 4 20.88 4 19.5ZM4 19.5C4 18.12 5.12 17 6.5 17H20")),
            Map.entry("course", List.of("M22 10L12 5L2 10L12 15L22 10Z", "M6 12V17C9 20 15 20 18 17V12")),
            Map.entry("alert", List.of(
                    "M21.73 18L13.73 4C13.37 3.37 12.71 2.99 11.99 2.99C11.27 2.99 10.61 3.37 10.25 4L2.25 18C1.89 18.62 1.89 19.39 2.25 20.01C2.61 20.63 3.28 21.01 4 21H20C20.71 21 21.37 20.61 21.73 20C22.09 19.38 22.09 18.62 21.73 18Z",
                    "M12 9V13M12 17H12.01")),
            Map.entry("check", List.of("M20 6L9 17L4 12")),
            Map.entry("minus", List.of("M5 12H19")),
            Map.entry("undo", List.of("M9 14L4 9L9 4", "M4 9H14.5C17.54 9 20 11.46 20 14.5C20 17.54 17.54 20 14.5 20H11")),
            Map.entry("redo", List.of("M15 14L20 9L15 4", "M20 9H9.5C6.46 9 4 11.46 4 14.5C4 17.54 6.46 20 9.5 20H13")),
            Map.entry("link", List.of("M10 13C11.3 14.7 13.8 15 15.5 13.7L18.5 10.7C20.1 9.1 20.1 6.5 18.5 4.9C16.9 3.3 14.3 3.3 12.7 4.9L11 6.6",
                    "M14 11C12.7 9.3 10.2 9 8.5 10.3L5.5 13.3C3.9 14.9 3.9 17.5 5.5 19.1C7.1 20.7 9.7 20.7 11.3 19.1L13 17.4")),
            Map.entry("image", List.of("M19 3H5C3.9 3 3 3.9 3 5V19C3 20.1 3.9 21 5 21H19C20.1 21 21 20.1 21 19V5C21 3.9 20.1 3 19 3Z",
                    "M8.5 10C9.33 10 10 9.33 10 8.5C10 7.67 9.33 7 8.5 7C7.67 7 7 7.67 7 8.5C7 9.33 7.67 10 8.5 10Z",
                    "M21 15L16 10L5 21")),
            Map.entry("play", List.of("M7 4V20L20 12L7 4Z")),
            Map.entry("video", List.of("M21 6H3C2.4 6 2 6.4 2 7V17C2 17.6 2.4 18 3 18H21C21.6 18 22 17.6 22 17V7C22 6.4 21.6 6 21 6Z",
                    "M10 9V15L15 12L10 9Z")),
            Map.entry("quote", List.of("M3 21C6 21 10 20 10 13V5C10 3.9 9.1 3 8 3H4C2.9 3 2 3.9 2 5V11C2 12.1 2.9 13 4 13H7C7 16 6 18 3 18V21Z",
                    "M15 21C18 21 22 20 22 13V5C22 3.9 21.1 3 20 3H16C14.9 3 14 3.9 14 5V11C14 12.1 14.9 13 16 13H19C19 16 18 18 15 18V21Z")),
            Map.entry("trash", List.of("M3 6H21", "M19 6V20C19 21.1 18.1 22 17 22H7C5.9 22 5 21.1 5 20V6", "M8 6V4C8 2.9 8.9 2 10 2H14C15.1 2 16 2.9 16 4V6")),
            Map.entry("handle", List.of("M9 6H9.01M9 12H9.01M9 18H9.01M15 6H15.01M15 12H15.01M15 18H15.01")),
            Map.entry("latex", List.of("M4 17L10 11L4 5M12 19H20")),
            Map.entry("maximize", List.of("M21 9V3H15M21 3L14 10M3 15V21H9M3 21L10 14")),
            Map.entry("tag", List.of(
                    "M12.586 2.586A2 2 0 0 0 11.172 2H4A2 2 0 0 0 2 4V11.172A2 2 0 0 0 2.586 12.586L11.29 21.29A2.426 2.426 0 0 0 14.71 21.29L21.29 14.71A2.426 2.426 0 0 0 21.29 11.29Z",
                    "M7.5 7.5H7.51")),
            Map.entry("more", List.of("M5 12H5.01M12 12H12.01M19 12H19.01")),
            Map.entry("eye", List.of(
                    "M2 12C2 12 5 5 12 5C19 5 22 12 22 12C22 12 19 19 12 19C5 19 2 12 2 12Z",
                    "M12 15C13.66 15 15 13.66 15 12C15 10.34 13.66 9 12 9C10.34 9 9 10.34 9 12C9 13.66 10.34 15 12 15Z")),
            Map.entry("group", List.of(
                    "M16 2H6C3.8 2 2 3.8 2 6V16C2 18.2 3.8 20 6 20H16C18.2 20 20 18.2 20 16V6C20 3.8 18.2 2 16 2Z",
                    "M11 7H7V11H11V7Z", "M17 13H13V17H17V13Z")),
            Map.entry("clock", List.of(
                    "M12 22C17.52 22 22 17.52 22 12C22 6.48 17.52 2 12 2C6.48 2 2 6.48 2 12C2 17.52 6.48 22 12 22Z",
                    "M12 6V12L16 14")),
            Map.entry("panel", List.of(
                    "M19 3H5C3.9 3 3 3.9 3 5V19C3 20.1 3.9 21 5 21H19C20.1 21 21 20.1 21 19V5C21 3.9 20.1 3 19 3Z",
                    "M9 3V21")),
            Map.entry("square", List.of(
                    "M19 3H5C3.9 3 3 3.9 3 5V19C3 20.1 3.9 21 5 21H19C20.1 21 21 20.1 21 19V5C21 3.9 20.1 3 19 3Z")),
            // Icons a type of card may take, for study.
            Map.entry("card", List.of(
                    "M19 4H5C3.9 4 3 4.9 3 6V18C3 19.1 3.9 20 5 20H19C20.1 20 21 19.1 21 18V6C21 4.9 20.1 4 19 4Z",
                    "M7 9H17M7 13H13")),
            Map.entry("check-square", List.of(
                    "M19 3H5C3.9 3 3 3.9 3 5V19C3 20.1 3.9 21 5 21H19C20.1 21 21 20.1 21 19V5C21 3.9 20.1 3 19 3Z",
                    "M8 12L11 15L16 9")),
            Map.entry("note", List.of("M15 21H5C3.9 21 3 20.1 3 19V5C3 3.9 3.9 3 5 3H19C20.1 3 21 3.9 21 5V15L15 21Z",
                    "M15 21V15H21")),
            Map.entry("exam", List.of(
                    "M16 4H18C19.1 4 20 4.9 20 6V20C20 21.1 19.1 22 18 22H6C4.9 22 4 21.1 4 20V6C4 4.9 4.9 4 6 4H8",
                    "M15 2H9C8.45 2 8 2.45 8 3V5C8 5.55 8.45 6 9 6H15C15.55 6 16 5.55 16 5V3C16 2.45 15.55 2 15 2Z",
                    "M9 14L11 16L15 12")),
            Map.entry("lecture", List.of("M2 3H22", "M21 3V14C21 15.1 20.1 16 19 16H5C3.9 16 3 15.1 3 14V3",
                    "M7 21L12 16L17 21")),
            Map.entry("flask", List.of(
                    "M10 2V9.5L4.2 19.4C3.6 20.6 4.4 22 5.7 22H18.3C19.6 22 20.4 20.6 19.8 19.4L14 9.5V2",
                    "M8.5 2H15.5", "M7 16H17")),
            Map.entry("code", List.of("M16 18L22 12L16 6", "M8 6L2 12L8 18")),
            Map.entry("globe", List.of(
                    "M12 22C17.52 22 22 17.52 22 12C22 6.48 17.52 2 12 2C6.48 2 2 6.48 2 12C2 17.52 6.48 22 12 22Z",
                    "M2 12H22", "M12 2C14.5 4.7 15.9 8.3 16 12C15.9 15.7 14.5 19.3 12 22C9.5 19.3 8.1 15.7 8 12C8.1 8.3 9.5 4.7 12 2Z")),
            Map.entry("target", List.of(
                    "M12 22C17.52 22 22 17.52 22 12C22 6.48 17.52 2 12 2C6.48 2 2 6.48 2 12C2 17.52 6.48 22 12 22Z",
                    "M12 18C15.31 18 18 15.31 18 12C18 8.69 15.31 6 12 6C8.69 6 6 8.69 6 12C6 15.31 8.69 18 12 18Z",
                    "M12 14C13.1 14 14 13.1 14 12C14 10.9 13.1 10 12 10C10.9 10 10 10.9 10 12C10 13.1 10.9 14 12 14Z")),
            Map.entry("bulb", List.of("M9 18H15", "M10 22H14",
                    "M15.1 14C15.3 13 15.7 12.3 16.5 11.5C17.4 10.6 18 9.4 18 8C18 4.7 15.3 2 12 2C8.7 2 6 4.7 6 8C6 9 6.2 10.2 7.5 11.5C8.2 12.2 8.7 13 8.9 14")),
            Map.entry("pencil", List.of("M12 20H21",
                    "M16.5 3.5C17.3 2.7 18.7 2.7 19.5 3.5C20.3 4.3 20.3 5.7 19.5 6.5L7 19L3 20L4 16L16.5 3.5Z")),
            Map.entry("star", List.of(
                    "M12 2L15.09 8.26L22 9.27L17 14.14L18.18 21.02L12 17.77L5.82 21.02L7 14.14L2 9.27L8.91 8.26L12 2Z")),
            Map.entry("flag", List.of("M4 15C4 15 5 14 8 14C11 14 13 16 16 16C19 16 20 15 20 15V3C20 3 19 4 16 4C13 4 11 2 8 2C5 2 4 3 4 3V15Z",
                    "M4 22V15")),
            Map.entry("people", List.of("M17 21V19C17 16.8 15.2 15 13 15H5C2.8 15 1 16.8 1 19V21",
                    "M9 11C11.2 11 13 9.2 13 7C13 4.8 11.2 3 9 3C6.8 3 5 4.8 5 7C5 9.2 6.8 11 9 11Z",
                    "M23 21V19C23 17.2 21.8 15.6 20 15.1M16 3.1C17.8 3.6 19 5.2 19 7C19 8.8 17.8 10.4 16 10.9")),
            Map.entry("calculator", List.of(
                    "M18 2H6C4.9 2 4 2.9 4 4V20C4 21.1 4.9 22 6 22H18C19.1 22 20 21.1 20 20V4C20 2.9 19.1 2 18 2Z",
                    "M8 6H16", "M8 11H8.01M12 11H12.01M16 11H16.01M8 15H8.01M12 15H12.01M16 15H16.01M8 19H8.01M12 19H12.01M16 19H16.01")));

    /** Icons of the module bar that Figma draws on an 18 by 18 grid, kept in its numbers. */
    private static final Map<String, List<String>> PATHS_18 = Map.ofEntries(
            Map.entry("bot", List.of(
                    "M4.5 6H13.5C14.3284 6 15 6.67157 15 7.5V13.5C15 14.3284 14.3284 15 13.5 15H4.5C3.67157 15 3 14.3284 3 13.5V7.5C3 6.67157 3.67157 6 4.5 6Z",
                    "M9 6V3", "M9 2.25H9.0075", "M6.75 9.75V11.25", "M11.25 9.75V11.25",
                    "M1.5 10.5H3", "M15 10.5H16.5")),
            Map.entry("tomato", List.of(
                    "M4.5 5.7C2.7 6.45 1.5 7.95 1.5 10.2C1.5 13.5 4.725 15.75 8.25 15.75C8.625 15.75 8.775 15.525 9 15.375C9.225 15.525 9.375 15.75 9.75 15.75C13.275 15.75 16.5 13.5 16.5 10.2C16.5 7.95 15.3 6.45 13.5 5.7",
                    "M3.9 10.05C3.975 11.7 4.875 12.9 6.45 13.5",
                    "M3.375 4.95L7.35 4.2L9 4.425L10.65 4.2L14.625 4.95L11.4 5.925L12.45 7.65L9.975 6.675L9 8.7L8.025 6.675L5.55 7.65L6.6 5.925L3.375 4.95Z",
                    "M9 4.35C9 3.3 9.225 2.475 9.9 1.875")),
            Map.entry("vault", List.of(
                    "M16.5 9H1.5M1.5 9L4.0875 3.8325C4.21168 3.58259 4.40312 3.37228 4.64028 3.22521C4.87745 3.07814 5.15094 3.00015 5.43 3H12.57C12.8491 3.00015 13.1226 3.07814 13.3597 3.22521C13.5969 3.37228 13.7883 3.58259 13.9125 3.8325L16.5 9V13.5C16.5 13.8978 16.342 14.2794 16.0607 14.5607C15.7794 14.842 15.3978 15 15 15H3C2.60218 15 2.22064 14.842 1.93934 14.5607C1.65804 14.2794 1.5 13.8978 1.5 13.5V9Z",
                    "M4.5 12H4.5075M7.5 12H7.5075")),
            Map.entry("shelf", List.of(
                    "M3 14.625V3.375C3 2.87772 3.19754 2.40081 3.54917 2.04917C3.90081 1.69754 4.37772 1.5 4.875 1.5H15V12.75M3 14.625C3 15.1223 3.19754 15.5992 3.54917 15.9508C3.90081 16.3025 4.37772 16.5 4.875 16.5H15V12.75M3 14.625C3 14.1277 3.19754 13.6508 3.54917 13.2992C3.90081 12.9475 4.37772 12.75 4.875 12.75H15")),
            Map.entry("sync", List.of(
                    "M17.25 3V7.5H12.75", "M0.75 15V10.5H5.25",
                    "M2.6325 6.75C3.01288 5.67508 3.65935 4.71404 4.51158 3.95656C5.36381 3.19907 6.39402 2.66982 7.50612 2.41819C8.61823 2.16656 9.77622 2.20072 10.8721 2.51749C11.9679 2.83426 12.9662 3.42331 13.7738 4.23L17.25 7.5M0.75 10.5L4.22625 13.77C5.03381 14.5767 6.03211 15.1657 7.12792 15.4825C8.22374 15.7993 9.38173 15.8334 10.4938 15.5818C11.6059 15.3302 12.6361 14.8009 13.4884 14.0434C14.3406 13.286 14.9871 12.3249 15.3675 11.25")),
            Map.entry("command", List.of(
                    "M13.5 2.25C12.9033 2.25 12.331 2.48705 11.909 2.90901C11.4871 3.33097 11.25 3.90326 11.25 4.5V13.5C11.25 14.0967 11.4871 14.669 11.909 15.091C12.331 15.5129 12.9033 15.75 13.5 15.75C14.0967 15.75 14.669 15.5129 15.091 15.091C15.5129 14.669 15.75 14.0967 15.75 13.5C15.75 12.9033 15.5129 12.331 15.091 11.909C14.669 11.4871 14.0967 11.25 13.5 11.25H4.5C3.90326 11.25 3.33097 11.4871 2.90901 11.909C2.48705 12.331 2.25 12.9033 2.25 13.5C2.25 14.0967 2.48705 14.669 2.90901 15.091C3.33097 15.5129 3.90326 15.75 4.5 15.75C5.09674 15.75 5.66903 15.5129 6.09099 15.091C6.51295 14.669 6.75 14.0967 6.75 13.5V4.5C6.75 3.90326 6.51295 3.33097 6.09099 2.90901C5.66903 2.48705 5.09674 2.25 4.5 2.25C3.90326 2.25 3.33097 2.48705 2.90901 2.90901C2.48705 3.33097 2.25 3.90326 2.25 4.5C2.25 5.09674 2.48705 5.66903 2.90901 6.09099C3.33097 6.51295 3.90326 6.75 4.5 6.75H13.5C14.0967 6.75 14.669 6.51295 15.091 6.09099C15.5129 5.66903 15.75 5.09674 15.75 4.5C15.75 3.90326 15.5129 3.33097 15.091 2.90901C14.669 2.48705 14.0967 2.25 13.5 2.25Z")),
            Map.entry("grid", List.of(
                    "M2.25 2.25H7.5V7.5H2.25V2.25Z", "M10.5 2.25H15.75V7.5H10.5V2.25Z",
                    "M10.5 10.5H15.75V15.75H10.5V10.5Z", "M2.25 10.5H7.5V15.75H2.25V10.5Z")));

    private Icons() {
    }

    public static Node icon(String name, double size) {
        return icon(name, size, Palette.TEXT_2);
    }

    /** The icon at that size in pixels, drawn with a {@link #STROKE} line whatever the size. */
    public static Node icon(String name, double size, Paint color) {
        // An empty 24 by 24 square keeps every icon on the same grid, whatever its drawing covers.
        javafx.scene.shape.Rectangle grid = new javafx.scene.shape.Rectangle(24, 24, Color.TRANSPARENT);
        Group group = new Group(grid);
        boolean small = PATHS_18.containsKey(name);
        // Paths of the 18 grid are drawn inside a group scaled to 24, from the corner.
        Group drawing = new Group();
        if (small) {
            drawing.getTransforms().add(new javafx.scene.transform.Scale(24.0 / 18, 24.0 / 18, 0, 0));
        }
        double unit = small ? 18 : 24;
        for (String path : small ? PATHS_18.get(name) : PATHS.getOrDefault(name, List.of())) {
            SVGPath shape = new SVGPath();
            shape.setContent(path);
            shape.setFill(Color.TRANSPARENT);
            shape.setStroke(color);
            // Drawn in a color of the text, the icon follows the theme when it changes.
            // DEFAULT is the TEXT_2 of the theme the app opened with: it still means the default
            // color after the theme changes, so the icon keeps following the theme.
            // Asked by the color itself first (Palette.TEXT, TEXT_2, TEXT_3 are objects of their own):
            // in a high contrast theme two of them have the same value, and only that tells them apart.
            if (color == DEFAULT || color == Palette.TEXT_2) {
                shape.getStyleClass().add("icon-default");
            } else if (color == Palette.TEXT) {
                shape.getStyleClass().add("icon-text");
            } else if (color == Palette.TEXT_3) {
                shape.getStyleClass().add("icon-faint");
            } else if (color.equals(Palette.TEXT_2)) {
                shape.getStyleClass().add("icon-default");
            } else if (color.equals(Palette.TEXT)) {
                shape.getStyleClass().add("icon-text");
            } else if (color.equals(Palette.TEXT_3)) {
                shape.getStyleClass().add("icon-faint");
            } else {
                // A color of a state or of an accent follows the theme too, as its variable.
                String variable = color instanceof Color plain ? Palette.variableOf(plain, THEMED) : null;
                if (variable != null) {
                    shape.setStyle("-fx-stroke: " + variable + ";");
                }
            }
            // A dot is a stroke of no length: with the thin line it would almost vanish.
            boolean dot = path.matches("(M[0-9.]+ [0-9.]+H[0-9.]+(01|0075))+");
            shape.setStrokeWidth((dot ? DOT : STROKE) * unit / size);
            shape.setStrokeLineCap(StrokeLineCap.ROUND);
            shape.setStrokeLineJoin(StrokeLineJoin.ROUND);
            drawing.getChildren().add(shape);
        }
        group.getChildren().add(drawing);
        double scale = size / 24;
        group.setScaleX(scale);
        group.setScaleY(scale);
        // The group is scaled around its centre; wrapping it keeps the layout at the wanted size.
        StackPane box = new StackPane(new Group(group));
        box.setMinSize(size, size);
        box.setPrefSize(size, size);
        box.setMaxSize(size, size);
        box.getStyleClass().add("icon");
        box.setMouseTransparent(true);
        return box;
    }

    /**
     * The Windows 11 caption glyphs, {@link #WINDOW_GLYPH} pixels wide with a line of one screen
     * pixel: "minimize", "maximize", "restore" (two squares, the back one only where it shows) and
     * "close". The color comes from the CSS (-fx-stroke of .window-glyph).
     */
    public static Node windowGlyph(String name) {
        return new WindowGlyph(name);
    }
}
