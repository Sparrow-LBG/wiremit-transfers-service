package com.wayne.transfers.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import com.wayne.transfers.config.TransferRules;
import com.wayne.transfers.dto.CreateTransferRequest;
import com.wayne.transfers.exception.BadRequestException;
import com.wayne.transfers.exception.ConflictException;
import com.wayne.transfers.exception.NotFoundException;
import com.wayne.transfers.model.Transfer;
import com.wayne.transfers.model.TransferStatus;
import com.wayne.transfers.repository.TransferRepository;

@Service
public class TransferService {

	private static final Logger log = LoggerFactory.getLogger(TransferService.class);

	private final TransferRepository repository;
	private final FeeCalculator feeCalculator;
	private final TransferRules rules;

	public TransferService(TransferRepository repository, FeeCalculator feeCalculator, TransferRules rules) {
		this.repository = repository;
		this.feeCalculator = feeCalculator;
		this.rules = rules;
	}

	public Transfer create(CreateTransferRequest request) {
		BigDecimal amount = validAmount(request.amount());
		checkRecipient(request.customerId(), request.recipientId());

		BigDecimal fee = feeCalculator.calculate(amount);
		try {
			return repository.insert(request.customerId(), request.recipientId(), amount, fee, amount.add(fee),
					TransferStatus.PENDING);
		}
		catch (DataIntegrityViolationException ex) {
			// The checks above passed, so either the data changed in between or a check is wrong.
			log.warn("The database rejected a transfer that passed validation", ex);
			throw new BadRequestException("transfer could not be created");
		}
	}

	public Transfer findById(long id) {
		return repository.findById(id)
				.orElseThrow(() -> new NotFoundException("transfer " + id + " not found"));
	}

	public Transfer cancel(long id) {
		Optional<Transfer> cancelled = repository.cancel(id);
		if (cancelled.isPresent()) {
			return cancelled.get();
		}
		// Nothing changed: either there is no such transfer (findById throws) or it is not pending.
		Transfer transfer = findById(id);
		throw new ConflictException("transfer " + id + " is " + transfer.status() + " and cannot be cancelled");
	}

	// status is the raw query parameter, null when there is none.
	public List<Transfer> findByCustomer(long customerId, String status) {
		TransferStatus filter = status == null ? null : parseStatus(status);
		if (!repository.customerExists(customerId)) {
			throw new NotFoundException("customer " + customerId + " not found");
		}
		return repository.findByCustomer(customerId, filter);
	}

	private static TransferStatus parseStatus(String value) {
		try {
			return TransferStatus.valueOf(value);
		}
		catch (IllegalArgumentException ex) {
			String allowed = Arrays.stream(TransferStatus.values()).map(Enum::name).collect(Collectors.joining(", "));
			throw new BadRequestException("status must be one of " + allowed);
		}
	}

	// Returns the amount at scale 2.
	private BigDecimal validAmount(BigDecimal amount) {
		if (amount.compareTo(rules.minAmount()) < 0 || amount.compareTo(rules.maxAmount()) > 0) {
			throw new BadRequestException(
					"amount must be between " + money(rules.minAmount()) + " and " + money(rules.maxAmount()));
		}
		// Trailing zeros are stripped first, so 100.500 is accepted and 100.001 is not.
		if (amount.stripTrailingZeros().scale() > 2) {
			throw new BadRequestException("amount must have at most 2 decimal places");
		}
		return amount.setScale(2, RoundingMode.HALF_UP);
	}

	private void checkRecipient(long customerId, long recipientId) {
		if (!repository.customerExists(customerId)) {
			throw new BadRequestException("customer " + customerId + " not found");
		}
		long ownerId = repository.findRecipientOwner(recipientId)
				.orElseThrow(() -> new BadRequestException("recipient " + recipientId + " not found"));
		if (ownerId != customerId) {
			throw new BadRequestException(
					"recipient " + recipientId + " does not belong to customer " + customerId);
		}
	}

	private static String money(BigDecimal value) {
		return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
	}

}
