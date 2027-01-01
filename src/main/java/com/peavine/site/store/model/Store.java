package com.peavine.site.store.model;

import com.peavine.site.shared.Versioned;
import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name="stores")
public class Store extends Versioned {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    private String storeCode;
    private String name;
    private String street;
    private String city;
    private String state;
    private String postalCode;
    private String country;
    private String timezone;
    private String phone;
    private String currency;
    private Boolean active;
}
