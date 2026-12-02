package dev.pots.dealing.adapter.in.fix;

import dev.pots.dealing.adapter.fix.FixProperties;
import dev.pots.dealing.application.port.in.HandleExecutionUseCase;
import java.math.BigDecimal;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import quickfix.ApplicationAdapter;
import quickfix.FieldNotFound;
import quickfix.Message;
import quickfix.SessionID;
import quickfix.field.AvgPx;
import quickfix.field.ClOrdID;
import quickfix.field.Currency;
import quickfix.field.MsgType;
import quickfix.field.OrdRejReason;
import quickfix.field.OrdStatus;
import quickfix.field.Text;

/**
 * Receives the broker's FIX {@code ExecutionReport}s and turns them into use case calls.
 *
 * <p>This class is the anti-corruption layer towards FIX on the way in. It reads only what the
 * service needs:
 *
 * <ul>
 *   <li>status Filled: the bulk order was executed, at the average price;
 *   <li>status Rejected: it was not, unless the reason is "duplicate order". That one only
 *       means we sent the same order twice and the broker kept the first, so it is ignored;
 *   <li>anything else (the "New" acknowledgement, for example) needs no action.
 * </ul>
 *
 * <p>The price is read as the decimal text that came over the wire, not through QuickFIX/J's
 * {@code double} accessor, so no precision is lost.
 *
 * <p>Known limit: if applying a report fails (the database is down, say), the report is logged
 * and lost, because the FIX session has already counted it as received. A production system
 * first stores the raw report in an inbox table and processes it from there.
 */
@Component
public class ExecutionReportListener extends ApplicationAdapter {

    private static final Logger log = LoggerFactory.getLogger(ExecutionReportListener.class);

    private final HandleExecutionUseCase handleExecution;
    private final String defaultCurrency;

    /**
     * Creates the listener.
     *
     * @param handleExecution use case that applies the broker's answers
     * @param properties session settings
     */
    public ExecutionReportListener(HandleExecutionUseCase handleExecution, FixProperties properties) {
        this.handleExecution = handleExecution;
        this.defaultCurrency = properties.currency();
    }

    /** Called by QuickFIX/J for every application message from the broker. */
    @Override
    public void fromApp(Message message, SessionID sessionId) throws FieldNotFound {
        if (!MsgType.EXECUTION_REPORT.equals(message.getHeader().getString(MsgType.FIELD))) {
            return;
        }
        String clientOrderId = message.getString(ClOrdID.FIELD);
        UUID bulkOrderId;
        try {
            bulkOrderId = UUID.fromString(clientOrderId);
        } catch (IllegalArgumentException e) {
            log.warn("Ignoring execution report for an order that is not ours: {}", clientOrderId);
            return;
        }
        try {
            apply(message, bulkOrderId);
        } catch (RuntimeException e) {
            log.error("Could not apply execution report for bulk order {}: {}", bulkOrderId, message, e);
        }
    }

    private void apply(Message report, UUID bulkOrderId) throws FieldNotFound {
        char status = report.getChar(OrdStatus.FIELD);
        if (status == OrdStatus.FILLED) {
            String currency = report.isSetField(Currency.FIELD) ? report.getString(Currency.FIELD) : defaultCurrency;
            handleExecution.filled(bulkOrderId, new BigDecimal(report.getString(AvgPx.FIELD)), currency);
        } else if (status == OrdStatus.REJECTED) {
            if (report.isSetField(OrdRejReason.FIELD) && report.getInt(OrdRejReason.FIELD) == OrdRejReason.DUPLICATE_ORDER) {
                return;
            }
            String reason = report.isSetField(Text.FIELD) ? report.getString(Text.FIELD) : "Rejected by the broker";
            handleExecution.rejected(bulkOrderId, reason);
        }
    }
}
