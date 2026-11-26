package hitmaster.services;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;
import java.util.UUID;

public class SessionManager {

    private String sessionId;

    private static SessionManager instance;

    private SessionManager() {}

    public static SessionManager getInstance() {
        if (instance == null) {
            instance = new SessionManager();
        }
        return instance;
    }
    
    public String getSessionId() {
        if (sessionId == null || sessionId.isEmpty() || sessionId.isBlank()) {
            sessionId = UUID.randomUUID().toString();
        }
        
        return sessionId;
    }

    public String getVersion() {
        Properties properties = new Properties();

        try (InputStream input = UpdateService.class.getClassLoader().getResourceAsStream("project.properties")) {
            if (input == null)
                return "unknown";

            properties.load(input);
            return properties.getProperty("version", "unknown");
        }
        catch (IOException e) {
            return "unknown";
        }
    }
}
