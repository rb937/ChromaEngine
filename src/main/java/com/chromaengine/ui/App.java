package com.chromaengine.ui;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.Group;
import javafx.scene.SnapshotParameters;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;
import javafx.scene.transform.Scale;
import javafx.geometry.Rectangle2D;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javafx.stage.Stage;

import java.io.IOException;

public class App extends Application {

    @Override
    public void start(Stage stage) throws IOException {
        var loader = new FXMLLoader(App.class.getResource("/com/chromaengine/classic.fxml"));
        Scene scene = new Scene(loader.load(), 1100, 820);
        PrimaryController controller = loader.getController();
        stage.setOnHidden(event -> controller.shutdown());
        scene.getStylesheets().add(App.class.getResource("/com/chromaengine/theme.css").toExternalForm());
        stage.setTitle("ChromaEngine");
        addIcons(stage);
        stage.setScene(scene);
        stage.setMinWidth(980);
        stage.setMinHeight(680);
        stage.show();
    }

    static void addIcons(Stage stage) throws IOException {
        var mark = new Group();
        var factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        double side = 0;
        try (var input = App.class.getResourceAsStream("/com/chromaengine/image/icon.svg")) {
            if (input == null) throw new IOException("Missing icon.svg");
            var reader = factory.createXMLStreamReader(input);
            while (reader.hasNext()) {
                if (reader.next() != XMLStreamConstants.START_ELEMENT) continue;
                if ("svg".equals(reader.getLocalName())) {
                    side = Double.parseDouble(reader.getAttributeValue(null, "viewBox").split(" ")[2]);
                } else if ("path".equals(reader.getLocalName())) {
                    var path = new SVGPath();
                    path.setContent(reader.getAttributeValue(null, "d"));
                    path.setFill(Color.web(reader.getAttributeValue(null, "fill")));
                    mark.getChildren().add(path);
                }
            }
            reader.close();
        } catch (XMLStreamException e) {
            throw new IOException("Invalid icon.svg", e);
        }
        if (side <= 0 || mark.getChildren().isEmpty()) throw new IOException("Empty icon.svg");
        var params = new SnapshotParameters();
        params.setFill(Color.TRANSPARENT);
        for (int size : new int[]{16, 32, 48, 64, 128, 256}) {
            params.setTransform(new Scale(size / side, size / side));
            params.setViewport(new Rectangle2D(0, 0, size, size));
            stage.getIcons().add(mark.snapshot(params, null));
        }
    }
}
