#!/usr/bin/env python3
"""Compare Blind499 outputs on the independent final 16-case reserve."""
import compare_blind499 as compare

if __name__ == '__main__':
    compare.CASES_SHA = '44b80cd922a725543682d71b78f2be00a40d340ca410c6c4d2610eb2455a8372'
    compare.main()
