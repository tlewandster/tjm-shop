package pl.tlewand.shop.repository;

import pl.tlewand.shop.model.order.Invoice;

import java.util.List;
import java.util.Optional;

public interface InvoiceRepository {
    void save(Invoice newInvoice);

    Optional<Invoice> find(long id);

    List<Invoice> findAll();
}
