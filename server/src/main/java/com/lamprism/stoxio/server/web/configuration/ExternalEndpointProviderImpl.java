package com.lamprism.stoxio.server.web.configuration;

import com.lamprism.stoxio.web.ExternalEndpointProvider;
import org.springframework.stereotype.Component;

/**
 * @author RollW
 */
@Component
public class ExternalEndpointProviderImpl implements ExternalEndpointProvider {
    @Override
    public String getExternalWebEndpoint() {
        return "http://localhost:5100";
    }

    @Override
    public String getExternalApiEndpoint() {
        return "http://localhost:5100";
    }
}
