Feature: Paying money into a pot from a bank account

  The account service takes the request, the ledger service collects the money from the bank
  (Open Banking: consent, customer authorisation, payment, signed webhook) and records it, and
  the portfolio service shows it. The services only talk through Kafka events and HTTP.

  Background:
    * def opened = call read('open-pot.feature') { type: 'ISA' }
    * def potId = opened.potId

  Scenario: An authorised payment settles the deposit and the money shows up everywhere
    # The customer asks to pay in 500 pounds. 202: accepted, not done yet.
    Given url accountUrl
    And path 'v1/pots', potId, 'deposits'
    And header Idempotency-Key = uuid()
    And request { amount: { amount: '500.00', currency: 'GBP' } }
    When method post
    Then status 202
    And match response.status == 'REQUESTED'
    * def depositId = response.id

    # The ledger service has heard about it over Kafka and created a consent at the bank.
    Given url ledgerUrl
    And path 'v1/deposits', depositId, 'payment'
    And retry until responseStatus == 200 && response.consentId != null
    When method get
    Then match response.status == 'AWAITING_AUTHORISATION'
    * def consentId = response.consentId

    # The customer approves the payment in their banking app.
    Given url bankUrl
    And path 'sandbox/consents', consentId, 'authorise'
    When method post
    Then status 200

    # The bank's webhooks drive the payment to the end, and the account service hears back.
    Given url accountUrl
    And path 'v1/pots', potId, 'deposits', depositId
    And retry until response.status == 'SETTLED'
    When method get
    Then status 200

    # The ledger is the source of truth for the money.
    Given url ledgerUrl
    And path 'v1/pots', potId, 'cash-balance'
    When method get
    Then status 200
    And match response contains { amount: '500.00', currency: 'GBP' }

    # The read model catches up a moment later.
    Given url portfolioUrl
    And path 'v1/pots', potId, 'portfolio'
    And retry until response.cash.length == 1
    When method get
    Then match response.cash == [{ amount: '500.00', currency: 'GBP' }]

  Scenario: A payment the bank declines fails the deposit and moves no money
    # The fake bank declines amounts that end in 13 pence.
    Given url accountUrl
    And path 'v1/pots', potId, 'deposits'
    And header Idempotency-Key = uuid()
    And request { amount: { amount: '20.13', currency: 'GBP' } }
    When method post
    Then status 202
    * def depositId = response.id

    Given url ledgerUrl
    And path 'v1/deposits', depositId, 'payment'
    And retry until responseStatus == 200 && response.consentId != null
    When method get
    * def consentId = response.consentId

    Given url bankUrl
    And path 'sandbox/consents', consentId, 'authorise'
    When method post
    Then status 200

    Given url accountUrl
    And path 'v1/pots', potId, 'deposits', depositId
    And retry until response.status == 'FAILED'
    When method get
    Then status 200

    Given url ledgerUrl
    And path 'v1/pots', potId, 'cash-balance'
    When method get
    Then match response contains { amount: '0.00' }

  Scenario: A customer who refuses the payment at the bank fails the deposit
    Given url accountUrl
    And path 'v1/pots', potId, 'deposits'
    And header Idempotency-Key = uuid()
    And request { amount: { amount: '75.00', currency: 'GBP' } }
    When method post
    Then status 202
    * def depositId = response.id

    Given url ledgerUrl
    And path 'v1/deposits', depositId, 'payment'
    And retry until responseStatus == 200 && response.consentId != null
    When method get
    * def consentId = response.consentId

    Given url bankUrl
    And path 'sandbox/consents', consentId, 'reject'
    When method post
    Then status 200

    Given url accountUrl
    And path 'v1/pots', potId, 'deposits', depositId
    And retry until response.status == 'FAILED'
    When method get
    Then status 200

  Scenario: Repeating a deposit request with the same key does not create a second deposit
    * def key = uuid()

    Given url accountUrl
    And path 'v1/pots', potId, 'deposits'
    And header Idempotency-Key = key
    And request { amount: { amount: '10.00', currency: 'GBP' } }
    When method post
    Then status 202
    * def first = response.id

    Given url accountUrl
    And path 'v1/pots', potId, 'deposits'
    And header Idempotency-Key = key
    And request { amount: { amount: '10.00', currency: 'GBP' } }
    When method post
    Then status 202
    And match response.id == first

  Scenario: A deposit over the ISA allowance is refused straight away
    Given url accountUrl
    And path 'v1/pots', potId, 'deposits'
    And header Idempotency-Key = uuid()
    And request { amount: { amount: '20000.01', currency: 'GBP' } }
    When method post
    Then status 422
    And match response.type == 'urn:pots:problem:isa-allowance-exceeded'
