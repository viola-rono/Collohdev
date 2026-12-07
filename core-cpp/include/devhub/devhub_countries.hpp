#pragma once

#include "devhub/devhub_types.hpp"

#include <optional>
#include <string>
#include <vector>

namespace devhub::countries {

/// Returns the complete ISO-3166 country & territory directory (240+ entries).
const std::vector<CountryRecord>& all_countries();

/// Searches countries by name, ISO code (case-insensitive), or dial code (with or without '+').
std::vector<CountryRecord> search_countries(const std::string& query);

/// Finds a country by ISO 3166-1 alpha-2 code (e.g., "NG", "US", "GB").
std::optional<CountryRecord> find_by_iso(const std::string& iso_code);

/// Silently infers the best matching country from device signals (network ISO, SIM ISO, MCC, timezone, locale).
CountryRecord infer_country_from_signals(const DeviceSignalInput& signals);

/// Computes Unicode flag emoji from a 2-letter ISO code.
std::string iso_to_flag(const std::string& iso_code);

} // namespace devhub::countries
