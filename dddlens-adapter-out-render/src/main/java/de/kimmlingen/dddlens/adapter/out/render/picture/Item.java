package de.kimmlingen.dddlens.adapter.out.render.picture;

/**
 * Element of a class diagram in the order the writers write it: a box, a frame or an edge.
 */
public sealed interface Item permits Box, Frame, Edge {
}
