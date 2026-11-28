package pl.tlewand.shop.repository;

import org.apache.commons.lang3.Validate;
import pl.tlewand.shop.model.order.Invoice;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryInvoiceRepository implements InvoiceRepository {

    private final Map<Long, Invoice> invoices = new ConcurrentHashMap<>();

    @Override
    public void save(Invoice newInvoice) {
        Validate.notNull(newInvoice, "Invoice being saved cannot be null");
        invoices.put(newInvoice.invoiceNumber(), newInvoice);
    }

    @Override
    public Optional<Invoice> find(long id) {
        return Optional.ofNullable(invoices.get(id));
    }

    @Override
    public List<Invoice> findAll() {
        return List.copyOf(invoices.values());
    }
}
