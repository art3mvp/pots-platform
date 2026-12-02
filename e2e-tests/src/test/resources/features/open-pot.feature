@ignore
Feature: Helper: open an account with one pot

  # Called by other features: * def opened = call read('open-pot.feature') { type: 'ISA' }
  # Returns accountId and potId.

  Scenario:
    Given url accountUrl
    And path 'v1/accounts'
    And header Idempotency-Key = uuid()
    And request { customerId: '#(uuid())', type: '#(type)', currency: 'GBP' }
    When method post
    Then status 201
    * def accountId = response.id

    Given url accountUrl
    And path 'v1/accounts', accountId, 'pots'
    And header Idempotency-Key = uuid()
    And request { name: 'House deposit', style: 'BALANCED', goal: { amount: '25000.00', currency: 'GBP' } }
    When method post
    Then status 201
    * def potId = response.id
