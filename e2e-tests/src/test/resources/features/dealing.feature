Feature: Buying an instrument in the daily dealing window

  The dealing service collects orders, adds them up at the cut-off and sends one order to the
  broker over FIX. The broker's fill comes back over FIX, and the portfolio service shows the
  holding.

  Scenario: Orders of two pots are executed together at the same price
    * def first = call read('open-pot.feature') { type: 'GIA' }
    * def second = call read('open-pot.feature') { type: 'GIA' }

    Given url dealingUrl
    And path 'v1/orders'
    And header Idempotency-Key = uuid()
    And request { potId: '#(first.potId)', isin: 'IE00B4L5Y983', side: 'BUY', quantity: '10' }
    When method post
    Then status 202
    And match response.status == 'ACCEPTED'
    * def firstOrder = response.id
    * def dealingDate = response.dealingDate

    Given url dealingUrl
    And path 'v1/orders'
    And header Idempotency-Key = uuid()
    And request { potId: '#(second.potId)', isin: 'IE00B4L5Y983', side: 'BUY', quantity: '2.5' }
    When method post
    Then status 202
    * def secondOrder = response.id

    # Close the window by hand instead of waiting for 14:00. Until the FIX session with the
    # broker is logged on the service answers 503, so the step is retried.
    Given url dealingUrl
    And path 'v1/dealing-windows', dealingDate, 'close'
    And retry until responseStatus == 200
    When method post
    Then match response.bulkOrdersSent == '#number'

    Given url dealingUrl
    And path 'v1/orders', firstOrder
    And retry until response.status == 'FILLED'
    When method get
    Then status 200

    Given url dealingUrl
    And path 'v1/orders', secondOrder
    And retry until response.status == 'FILLED'
    When method get
    Then status 200

    # 10 units at the broker's price of 82.14 is 821.40.
    Given url portfolioUrl
    And path 'v1/pots', first.potId, 'portfolio'
    And retry until response.holdings.length == 1
    When method get
    Then match response.holdings[0] == { isin: 'IE00B4L5Y983', quantity: '10', lastPrice: '82.14', value: { amount: '821.40', currency: 'GBP' } }

    Given url portfolioUrl
    And path 'v1/pots', second.potId, 'portfolio'
    And retry until response.holdings.length == 1
    When method get
    Then match response.holdings[0].quantity == '2.5'

  Scenario: An order for an instrument the broker does not trade is rejected
    * def opened = call read('open-pot.feature') { type: 'GIA' }

    Given url dealingUrl
    And path 'v1/orders'
    And header Idempotency-Key = uuid()
    And request { potId: '#(opened.potId)', isin: 'GB00UNKNOWN7', side: 'BUY', quantity: '1' }
    When method post
    Then status 202
    * def orderId = response.id
    * def dealingDate = response.dealingDate

    Given url dealingUrl
    And path 'v1/dealing-windows', dealingDate, 'close'
    And retry until responseStatus == 200
    When method post

    Given url dealingUrl
    And path 'v1/orders', orderId
    And retry until response.status == 'REJECTED'
    When method get
    Then status 200
