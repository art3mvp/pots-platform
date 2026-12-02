function fn() {
  // Asynchronous steps are awaited with "retry until": up to 30 seconds, asking twice a second.
  karate.configure('retry', { count: 60, interval: 500 });
  karate.configure('connectTimeout', 5000);
  karate.configure('readTimeout', 10000);
  return {
    accountUrl: karate.properties['accountUrl'],
    ledgerUrl: karate.properties['ledgerUrl'],
    dealingUrl: karate.properties['dealingUrl'],
    portfolioUrl: karate.properties['portfolioUrl'],
    bankUrl: karate.properties['bankUrl'],
    gatewayUrl: karate.properties['gatewayUrl'],
    uuid: function () { return java.util.UUID.randomUUID() + ''; }
  };
}
