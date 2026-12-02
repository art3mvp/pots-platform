package dev.pots.dealing.adapter.fix;

import dev.pots.dealing.adapter.in.fix.ExecutionReportListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;
import quickfix.ConfigError;
import quickfix.DefaultMessageFactory;
import quickfix.MemoryStoreFactory;
import quickfix.SLF4JLogFactory;
import quickfix.SessionID;
import quickfix.SessionSettings;
import quickfix.SocketInitiator;

/**
 * Keeps the FIX session with the broker open for the life of the application.
 *
 * <p>This service is the <em>initiator</em>: it connects to the broker, logs on, and reconnects
 * by itself when the connection drops. QuickFIX/J runs the session layer (logon, heartbeats,
 * sequence numbers, resending missed messages); the order and execution messages are handled
 * by the gateway and the listener.
 *
 * <p>Sequence numbers are kept in memory and reset at every logon, which keeps local runs
 * simple. A production session stores them on disk or in a database so that messages missed
 * during a disconnect are resent after reconnecting.
 */
@Component
@ConditionalOnProperty(name = "pots.broker.fix.enabled", havingValue = "true", matchIfMissing = true)
public class FixInitiator implements SmartLifecycle {

    private final FixProperties properties;
    private final ExecutionReportListener listener;
    private SocketInitiator initiator;

    /**
     * Creates the initiator.
     *
     * @param properties session settings
     * @param listener receives the broker's messages
     */
    public FixInitiator(FixProperties properties, ExecutionReportListener listener) {
        this.properties = properties;
        this.listener = listener;
    }

    @Override
    public synchronized void start() {
        try {
            SessionSettings settings = new SessionSettings();
            SessionID session = properties.sessionId();
            settings.setString(session, "ConnectionType", "initiator");
            settings.setString(session, "SocketConnectHost", properties.host());
            settings.setLong(session, "SocketConnectPort", properties.port());
            settings.setString(session, "StartTime", "00:00:00");
            settings.setString(session, "EndTime", "00:00:00");
            settings.setLong(session, "HeartBtInt", 30);
            settings.setLong(session, "ReconnectInterval", 2);
            settings.setString(session, "ResetOnLogon", "Y");
            settings.setString(session, "UseDataDictionary", "Y");
            settings.setString(session, "DataDictionary", "FIX44.xml");
            initiator = new SocketInitiator(
                    listener, new MemoryStoreFactory(), settings, new SLF4JLogFactory(settings), new DefaultMessageFactory());
            initiator.start();
        } catch (ConfigError e) {
            throw new IllegalStateException("Cannot start the FIX initiator", e);
        }
    }

    @Override
    public synchronized void stop() {
        if (initiator != null) {
            initiator.stop();
            initiator = null;
        }
    }

    @Override
    public synchronized boolean isRunning() {
        return initiator != null;
    }
}
