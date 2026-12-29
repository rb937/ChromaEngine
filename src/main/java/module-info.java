module com.chromaengine {
    requires java.desktop;
    requires java.xml;
    requires transitive javafx.graphics;
    requires javafx.controls;
    requires javafx.fxml;
    requires javafx.swing;

    exports com.chromaengine.ui;
    opens com.chromaengine.ui to javafx.fxml;
}
