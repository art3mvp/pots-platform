/**
 * A fake executing broker that accepts orders over FIX 4.4.
 *
 * <p>FIX (Financial Information eXchange) is the protocol trading firms use to send orders to
 * brokers and exchanges. Two things are worth knowing to read this code:
 *
 * <ul>
 *   <li>A <em>session</em> is a long-lived TCP connection between two named parties. The
 *       session layer logs on, sends heartbeats and numbers every message, so a gap is detected
 *       and the missing messages are sent again. QuickFIX/J does all of that.
 *   <li>On top of it travel <em>application messages</em>. This broker understands one,
 *       {@code NewOrderSingle} (type D), and answers with {@code ExecutionReport}s (type 8):
 *       first "New" to acknowledge the order, then "Filled" with the price, or "Rejected".
 * </ul>
 *
 * <p>It is a test double: every market order for a known instrument fills at once, in full, at
 * a configured price. A repeated {@code ClOrdID} (the client's order id) is rejected as a
 * duplicate, as real brokers do, so a client that sends an order twice cannot buy twice.
 */
package dev.pots.fakebroker;
