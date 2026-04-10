# Variables
JC = javac
JVM = java
MAIN = DigestCalculator
SRC_DIR = .
BIN_DIR = .
SOURCES = $(wildcard $(SRC_DIR)/*.java)
CLASSES = $(SOURCES:$(SRC_DIR)/%.java=$(BIN_DIR)/%.class)
ARGS = "SHA256" "Arquivos/" "ArqListaDigest.xml"

# Default target
all: $(CLASSES)

# Rule to compile .java to .class
$(BIN_DIR)/%.class: $(SRC_DIR)/%.java # creates one .class file for each .java ('%' is a wildcard, like '*')
	$(JC) -cp $(SRC_DIR) $< 

# Run the program
run: all
	$(JVM) -cp $(BIN_DIR) $(MAIN) ${ARGS}