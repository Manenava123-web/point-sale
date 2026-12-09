package mx.com.sale.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@Profile("local")
public class LocalBrowserOpener {

    @Value("${server.port:8080}")
    private int port;

    @Value("${point-sale.open-browser:true}")
    private boolean openBrowser;

    @EventListener(ApplicationReadyEvent.class)
    public void openWhenReady() {
        if (openBrowser) {
            LocalInstall.openBrowser(port);
        }
    }
}
