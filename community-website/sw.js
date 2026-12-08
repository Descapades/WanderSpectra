
'use strict';

self.addEventListener('push', event => {
    let data = {};

    try {
        data = event.data ? event.data.json() : {};
    } catch (error) {
        console.error('Invalid push notification payload:', error);
    }

   const title = data.type === 'TEST_NOTIFICATION'
       ? 'WanderSpectra Test'
       : data.type === 'COMMUNITY_ALERT_RESOLVED'
           ? 'WanderSpectra - Child Found Safe'
           : 'WanderSpectra Community Alert';

    const options = {
        body: data.body || 'A new community safety alert is available.',
        icon: '/assets/logo.png',
        badge: '/assets/logo.png',
        tag: data.alertId || 'wanderspectra-community',
        data: {
            url: data.url || '/'
        }
    };

    event.waitUntil(
        self.registration.showNotification(title, options)
    );
});

self.addEventListener('notificationclick', event => {
    event.notification.close();

    const targetUrl = new URL(
        event.notification.data?.url || '/',
        self.location.origin
    );

    // Only allow navigation within our own website.
    if (targetUrl.origin !== self.location.origin) {
        return;
    }

    event.waitUntil(
        clients.openWindow(targetUrl.href)
    );
});
