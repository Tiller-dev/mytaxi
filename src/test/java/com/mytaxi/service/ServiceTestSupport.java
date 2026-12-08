package com.mytaxi.service;

import com.mytaxi.domain.Discount;
import com.mytaxi.domain.Driver;
import com.mytaxi.domain.Owner;
import com.mytaxi.domain.Passenger;
import com.mytaxi.domain.Role;
import com.mytaxi.domain.Taxi;
import com.mytaxi.domain.AppUser;
import com.mytaxi.repo.AppUserRepository;
import com.mytaxi.repo.DiscountRepository;
import com.mytaxi.repo.DriverRepository;
import com.mytaxi.repo.LocationRepository;
import com.mytaxi.repo.OwnerRepository;
import com.mytaxi.repo.PassengerRepository;
import com.mytaxi.repo.TaxiRepository;
import com.mytaxi.repo.TripRepository;
import com.mytaxi.repo.PaymentRepository;
import com.mytaxi.repo.WalletTransactionRepository;
import com.mytaxi.repo.DailyCheckInRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Shared builders for the service tests: each test starts from a clean database. */
public abstract class ServiceTestSupport {

    @Autowired protected AppUserRepository users;
    @Autowired protected DriverRepository drivers;
    @Autowired protected PassengerRepository passengers;
    @Autowired protected OwnerRepository owners;
    @Autowired protected TaxiRepository taxis;
    @Autowired protected DiscountRepository discounts;
    @Autowired protected LocationRepository locations;
    @Autowired protected TripRepository trips;
    @Autowired protected PaymentRepository payments;
    @Autowired protected WalletTransactionRepository walletTx;
    @Autowired protected DailyCheckInRepository checkIns;
    @Autowired protected PasswordEncoder encoder;

    protected void wipe() {
        payments.deleteAll();
        trips.deleteAll();
        walletTx.deleteAll();
        checkIns.deleteAll();
        locations.deleteAll();
        discounts.deleteAll();
        drivers.deleteAll();
        taxis.deleteAll();
        passengers.deleteAll();
        owners.deleteAll();
        users.deleteAll();
    }

    protected AppUser user(String username, Role role) {
        AppUser u = new AppUser();
        u.setUsername(username);
        u.setEmail(username + "@test.local");
        u.setFullName("Test " + username);
        u.setPhone("0800000000");
        u.setPasswordHash(encoder.encode("secret123"));
        u.setRole(role);
        return users.save(u);
    }

    protected Passenger passenger(String username, String balance) {
        Passenger p = new Passenger();
        p.setUser(user(username, Role.PASSENGER));
        p.setWalletBalance(new BigDecimal(balance));
        return passengers.save(p);
    }

    protected Owner owner(String username) {
        Owner o = new Owner();
        o.setUser(user(username, Role.OWNER));
        return owners.save(o);
    }

    protected Taxi taxi(Owner owner, String registration) {
        Taxi t = new Taxi();
        t.setRegistration(registration);
        t.setModel("Test Taxi");
        t.setOwner(owner);
        return taxis.save(t);
    }

    protected Driver driver(String username, Owner owner, Taxi taxi) {
        Driver d = new Driver();
        d.setUser(user(username, Role.DRIVER));
        d.setOwner(owner);
        d.setTaxi(taxi);
        return drivers.save(d);
    }

    protected Discount discount(Passenger p, String label, String pct, LocalDate from, LocalDate to) {
        Discount d = new Discount();
        d.setPassenger(p);
        d.setLabel(label);
        d.setPercentage(new BigDecimal(pct));
        d.setValidFrom(from);
        d.setValidTo(to);
        return discounts.save(d);
    }
}
