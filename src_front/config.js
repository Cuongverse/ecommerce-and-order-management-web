/*
 * Frontend configuration.
 *
 * Leave API_BASE empty to use the defaults in api.js:
 *   - Local development (localhost / 127.0.0.1): http://localhost:5432
 *   - A frontend deployed on the same origin as the backend: current origin
 *
 * When frontend and backend are hosted separately, set API_BASE to the backend
 * origin, for example: https://api.example.com (no trailing slash required).
 */
const isLocalFrontend = typeof window !== 'undefined' && (
    window.location.protocol === 'file:'
    || ['localhost', '127.0.0.1', '::1', ''].includes(window.location.hostname)
);

window.APP_CONFIG = Object.assign({
    API_BASE: isLocalFrontend
        ? ''
        : 'https://ecommerce-and-order-management-web-production.up.railway.app'
}, window.APP_CONFIG || {});
