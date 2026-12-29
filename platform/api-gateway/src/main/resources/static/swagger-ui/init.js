SwaggerUIBundle({
  dom_id: '#swagger-ui',
  configUrl: '/v3/api-docs/swagger-config',
  presets: [SwaggerUIBundle.presets.apis, SwaggerUIStandalonePreset],
  layout: 'StandaloneLayout',
  deepLinking: true,
  displayRequestDuration: true,
  persistAuthorization: false,
  validatorUrl: null,
  queryConfigEnabled: false,
  requestInterceptor(request) {
    const url = new URL(request.url, window.location.origin);
    if (url.origin !== window.location.origin) throw new Error('Use the local Gateway only.');
    request.redirect = 'error';
    return request;
  }
});
