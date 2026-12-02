package dev.pots.fakebroker;

import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;
import quickfix.Application;
import quickfix.ConfigError;
import quickfix.DefaultMessageFactory;
import quickfix.DoNotSend;
import quickfix.FieldNotFound;
import quickfix.IncorrectDataFormat;
import quickfix.IncorrectTagValue;
import quickfix.MemoryStoreFactory;
import quickfix.Message;
import quickfix.RejectLogon;
import quickfix.SLF4JLogFactory;
import quickfix.SessionID;
import quickfix.SessionSettings;
import quickfix.SocketAcceptor;
import quickfix.UnsupportedMessageType;

/**
 * Runs the FIX acceptor (the server side of a FIX session) for the life of the application.
 *
 * <p>The session is configured in code rather than in the usual QuickFIX/J settings file, so
 * the port and names come from Spring configuration like everything else.
 */
@Component
public class FixAcceptor implements SmartLifecycle, Application {

    private final BrokerProperties properties;
    private final OrderDesk orderDesk;
    private SocketAcceptor acceptor;

    /**
     * Creates the acceptor.
     *
     * @param properties settings
     * @param orderDesk handles the orders that arrive
     */
    public FixAcceptor(BrokerProperties properties, OrderDesk orderDesk) {
        this.properties = properties;
        this.orderDesk = orderDesk;
    }

    @Override
    public synchronized void start() {
        try {
            SessionSettings settings = new SessionSettings();
            SessionID session = new SessionID("FIX.4.4", properties.brokerCompId(), properties.clientCompId());
            settings.setString(session, "ConnectionType", "acceptor");
            settings.setLong(session, "SocketAcceptPort", properties.port());
            // The session is always open; real venues have opening hours.
            settings.setString(session, "StartTime", "00:00:00");
            settings.setString(session, "EndTime", "00:00:00");
            // Check every incoming message against the FIX 4.4 dictionary.
            settings.setString(session, "UseDataDictionary", "Y");
            settings.setString(session, "DataDictionary", "FIX44.xml");
            // Sequence numbers live in memory, so both sides start again from 1 at each logon.
            settings.setString(session, "ResetOnLogon", "Y");
            acceptor = new SocketAcceptor(
                    this, new MemoryStoreFactory(), settings, new SLF4JLogFactory(settings), new DefaultMessageFactory());
            acceptor.start();
        } catch (ConfigError e) {
            throw new IllegalStateException("Cannot start the FIX acceptor", e);
        }
    }

    @Override
    public synchronized void stop() {
        if (acceptor != null) {
            acceptor.stop();
            acceptor = null;
        }
    }

    @Override
    public synchronized boolean isRunning() {
        return acceptor != null;
    }

    /** Passes application messages to the order desk. */
    @Override
    public void fromApp(Message message, SessionID sessionId)
            throws FieldNotFound, IncorrectDataFormat, IncorrectTagValue, UnsupportedMessageType {
        orderDesk.crack(message, sessionId);
    }

    @Override
    public void onCreate(SessionID sessionId) {
    }

    @Override
    public void onLogon(SessionID sessionId) {
    }

    @Override
    public void onLogout(SessionID sessionId) {
    }

    @Override
    public void toAdmin(Message message, SessionID sessionId) {
    }

    @Override
    public void fromAdmin(Message message, SessionID sessionId)
            throws FieldNotFound, IncorrectDataFormat, IncorrectTagValue, RejectLogon {
    }

    @Override
    public void toApp(Message message, SessionID sessionId) throws DoNotSend {
    }
}
