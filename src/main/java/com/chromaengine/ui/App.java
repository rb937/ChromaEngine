package com.chromaengine.ui;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.image.Image;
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
        stage.getIcons().add(new Image(getClass().getResourceAsStream("/com/chromaengine/image/icon.png")));
        stage.setScene(scene);
        stage.setMinWidth(980);
        stage.setMinHeight(680);
        stage.show();
    }
}
