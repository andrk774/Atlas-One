#!/usr/bin/env python3
"""Use the same blind comparison rules with the independently pinned 14-case set."""
import compare_blind499 as compare

if __name__ == '__main__':
    compare.CASES_SHA = 'e6c9ef934b2b9b50ffc188a4fc325db891b59bfd84d72c382caff7ef3c6bae09'
    compare.main()
