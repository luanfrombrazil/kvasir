module io.github.luanfrombrazil.kvasir {
    requires javafx.controls;
    requires javafx.web;
    requires javafx.media;
    requires org.commonmark;
    requires org.commonmark.ext.gfm.tables;
    requires org.commonmark.ext.gfm.strikethrough;
    requires org.commonmark.ext.task.list.items;
    requires org.snakeyaml.engine.v2;
    requires java.desktop;
    requires java.prefs;
    requires java.logging;
    requires java.xml;
    requires java.net.http;
    requires jdk.httpserver;
    requires org.fxmisc.richtext;
    requires org.fxmisc.flowless;
    requires org.fxmisc.undo;
    requires reactfx;
    requires org.apache.pdfbox;

    exports io.github.luanfrombrazil.kvasir.app to javafx.graphics;
    exports io.github.luanfrombrazil.kvasir.graph.lab to javafx.graphics;
}
