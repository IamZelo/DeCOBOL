# AWS CardDemo integration

Reference: https://github.com/aws-samples/aws-mainframe-modernization-carddemo/tree/main

CardDemo is the eventual integration benchmark, not the first implementation target. It involves COBOL online and batch flows, CICS, BMS screens, VSAM, JCL, copybooks and cross-program dependencies. This summary comes from earlier discussions; no fresh repository inspection or exact file inventory has been performed for this starter.

When ready, clone separately, pin a commit, inspect license and inventory actual files. Build a manifest of programs, copybooks, BMS maps, JCL jobs, datasets, external calls and dependencies. Identify dialect and preprocessing requirements. Start with a small isolated program or pure paragraph whose dependencies can be resolved. Track unsupported constructs and adapter requirements. Do not claim end-to-end equivalence without an appropriate legacy execution oracle and fixtures. Do not invent filenames, transaction IDs, layouts or dependencies.
