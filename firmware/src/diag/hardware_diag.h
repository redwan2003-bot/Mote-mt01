#pragma once
#include <stdint.h>
#include <stdbool.h>

namespace lilbean {

void hardware_diag_init();
void hardware_diag_poll();
void hardware_diag_run_full_suite();

} // namespace lilbean
