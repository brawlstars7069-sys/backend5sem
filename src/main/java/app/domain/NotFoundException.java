package app.domain;

public class NotFoundException extends DomainException {
    public NotFoundException(String entity, Long id) {
        super(entity + " с ID " + id + " не найден");
    }
}
