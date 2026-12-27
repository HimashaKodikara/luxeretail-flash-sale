package com.luxeretail.inventory.repository;

import com.luxeretail.inventory.model.Product;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductRepository extends JpaRepository<Product, String> {

    /**
     * Atomic "check-and-decrement" in a single SQL statement. The WHERE clause makes
     * the database reject the update when stock is too low, so concurrent shoppers can
     * never oversell - no read-modify-write race and no application-level lock.
     *
     * @return 1 when the stock was reserved, 0 when the SKU is unknown or sold out
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Product p set p.availableQty = p.availableQty - :qty "
            + "where p.sku = :sku and p.availableQty >= :qty")
    int reserve(@Param("sku") String sku, @Param("qty") int qty);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Product p set p.availableQty = p.availableQty + :qty where p.sku = :sku")
    int release(@Param("sku") String sku, @Param("qty") int qty);
}
