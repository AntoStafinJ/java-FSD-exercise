package com.ridehailing.service;

import com.ridehailing.model.user.Customer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class CustomerService {

    private final List<Customer> customers = new ArrayList<>();

    public Customer register(Customer customer) {
        if (customer == null) {
            throw new IllegalArgumentException("Customer cannot be null");
        }
        customers.add(customer);
        return customer;
    }

    public List<Customer> allCustomers() {
        return Collections.unmodifiableList(customers);
    }
}
