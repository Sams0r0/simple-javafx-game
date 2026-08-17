package application;
	
import javafx.application.Application;
import javafx.stage.Stage;

/** 应用程序入口：启动 JavaFX 并将主舞台交给 {@link GameLauncher} 管理。 */
public class Main extends Application {
	@Override
	public void start(Stage primaryStage) {
		try {
			new GameLauncher().start(primaryStage);
		} catch(Exception e) {
			e.printStackTrace();
		}
	}
	
	public static void main(String[] args) {
		launch(args);
	}
}
