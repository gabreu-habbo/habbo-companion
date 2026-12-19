package gbuild;

import gearth.extensions.ExtensionInfo;
import gearth.extensions.ThemedExtensionFormCreator;
import javafx.stage.Stage;

import java.net.URL;

public class GBuildLauncher extends ThemedExtensionFormCreator {

    @Override
    protected String getTitle() {
        return "G-Build " + GBuild.class.getAnnotation(ExtensionInfo.class).Version();
    }

    @Override
    protected URL getFormResource() {
        return getClass().getResource("/gbuild/gbuild.fxml");
    }

    @Override
    protected void initialize(Stage primaryStage) {
        primaryStage.getScene().getStylesheets().add(getClass().getResource("/gbuild/styles.css").toExternalForm());
        primaryStage.setMinWidth(380);
        primaryStage.setMinHeight(300);
    }

    public static void main(String[] args) {
        runExtensionForm(args, GBuildLauncher.class);
    }
}
