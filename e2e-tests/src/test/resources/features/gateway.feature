Feature: A client app reaches every service through one address

  The app only knows the gateway. The gateway forwards each path to the service that owns it
  and keeps internal endpoints off the public address.

  Scenario: Open an account, pay in and see the money, all through the gateway
    * def customerId = uuid()

    Given url gatewayUrl
    And path 'v1/accounts'
    And header Idempotency-Key = uuid()
    And request { customerId: '#(customerId)', type: 'GIA', currency: 'GBP' }
    When method post
    Then status 201
    * def accountId = response.id

    Given url gatewayUrl
    And path 'v1/accounts', accountId, 'pots'
    And header Idempotency-Key = uuid()
    And request { name: 'Rainy day', style: 'CAUTIOUS', goal: { amount: '1000.00', currency: 'GBP' } }
    When method post
    Then status 201
    * def potId = response.id

    Given url gatewayUrl
    And path 'v1/pots', potId, 'deposits'
    And header Idempotency-Key = uuid()
    And request { amount: { amount: '75.00', currency: 'GBP' } }
    When method post
    Then status 202
    * def depositId = response.id

    # Served by the ledger service.
    Given url gatewayUrl
    And path 'v1/deposits', depositId, 'payment'
    And retry until responseStatus == 200 && response.consentId != null
    When method get
    * def consentId = response.consentId

    # Served by the bank stand-in.
    Given url gatewayUrl
    And path 'sandbox/consents', consentId, 'authorise'
    When method post
    Then status 200

    # Served by the portfolio service.
    Given url gatewayUrl
    And path 'v1/pots', potId, 'portfolio'
    And retry until responseStatus == 200 && response.cash.length == 1
    When method get
    Then match response.cash == [{ amount: '75.00', currency: 'GBP' }]

    # What an app needs to rebuild its screens after a restart: it only remembers the customer.
    Given url gatewayUrl
    And path 'v1/accounts'
    And param customerId = customerId
    When method get
    Then status 200
    And match response[*].id == [ '#(accountId)' ]

    Given url gatewayUrl
    And path 'v1/pots', potId, 'deposits'
    And retry until responseStatus == 200 && response[0].status == 'SETTLED'
    When method get
    Then match response[*].id == [ '#(depositId)' ]

    Given url gatewayUrl
    And path 'v1/orders'
    And param potId = potId
    When method get
    Then status 200
    And match response == []

  Scenario: The instruments on offer are listed with a price
    Given url gatewayUrl
    And path 'v1/instruments'
    When method get
    Then status 200
    And match response contains { isin: 'IE00B4L5Y983', name: 'Global Equity ETF', indicativePrice: { amount: '82.14', currency: 'GBP' } }

  Scenario: Internal endpoints are not reachable through the gateway
    Given url gatewayUrl
    And path 'v1/webhooks/bank'
    And request {}
    When method post
    Then status 404

    Given url gatewayUrl
    And path 'v1/dealing-windows', '2026-01-05', 'close'
    And request {}
    When method post
    Then status 404
