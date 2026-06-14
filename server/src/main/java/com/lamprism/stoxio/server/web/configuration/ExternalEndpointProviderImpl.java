package com.lamprism.stoxio.server.web.configuration;

import org.springframework.stereotype.Component;
import com.lamprism.stoxio.web.ExternalEndpointProvider;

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
