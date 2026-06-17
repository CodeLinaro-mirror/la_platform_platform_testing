#!/bin/bash

# Filter for python files in any sdv folder
FILES=()
for file in "$@"; do
    if [[ "$file" == *.py && "$file" == *"/sdv/"* && -f "$file" ]]; then
        FILES+=("$file")
    fi
done

if [ ${#FILES[@]} -eq 0 ]; then
    exit 0
fi

echo "Running pyformat on ${#FILES[@]} file(s)..."
if ! pyformat -i --indent_size 4 "${FILES[@]}"; then
    echo "Error running pyformat."
    exit 1
fi

if ! git diff --quiet "${FILES[@]}"; then
    echo "========================================================================="
    echo "pyformat modified some files. Please 'git add' them and amend your commit"
    echo "========================================================================="
    exit 1
fi
